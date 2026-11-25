package app.sirrak.engine.llamacpp.hourglass

import app.sirrak.engine.llamacpp.hourglass.HourglassGguf.Tensor
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Kotlin port of the reference decoder for arabic-char-chat-28m (`modeling_hourglass.Decoder` in the
 * model repo, and its JavaScript twin `js/hourglass.js`). One token is one character.
 *
 * Shape of the network: 2 pre blocks at the char rate (sliding-window attention), every 4 chars are
 * pooled into one chunk vector that runs through 8 mid blocks (full causal attention over chunks),
 * the latest *completed* chunk is projected back up and added to each char, then 2 post blocks and the
 * head. Blocks are pre-RMSNorm attention with QK-norm, adjacent-pair RoPE and a sigmoid output gate,
 * followed by a SwiGLU feed-forward.
 *
 * Each [State] owns its caches and scratch buffers, so the conditional and the cfg (unconditional)
 * stream can step on different threads at the same time.
 */
class HourglassModel(g: HourglassGguf) {
    private val a = g.architecture
    val d: Int
    private val h: Int
    private val hd: Int
    private val k: Int
    private val window: Int
    private val eps: Float
    val contextLength: Int
    private val inv: FloatArray
    private val pre: List<Block>
    private val mid: List<Block>
    private val post: List<Block>
    private val emb: Tensor
    private val pool: Tensor
    private val up: Tensor
    private val nullChunk: FloatArray
    private val norm: FloatArray
    private val head: Tensor
    val vocabSize: Int
    private val ff: Int
    val eos: Int
    private val itos: Array<String>
    private val stoi: Map<Int, Int>

    init {
        require(a == HourglassGguf.ARCH) { "architecture $a" }
        fun key(s: String) = "$a.$s"
        d = g.int(key("embedding_length"))
        h = g.int(key("attention.head_count"))
        hd = d / h
        k = g.int(key("shorten_factor"))
        window = g.int(key("attention.sliding_window"))
        eps = g.float(key("attention.layer_norm_rms_epsilon"))
        contextLength = g.int(key("context_length"))
        val base = g.float(key("rope.freq_base")).toDouble()
        inv = FloatArray(hd / 2) { (1.0 / base.pow(2.0 * it / hd)).toFloat() }
        val t = g.tensors
        // F16 files: widen halves to floats once (the q8_0 files keep int8 + scales).
        fun need(n: String): Tensor {
            val x = t[n] ?: throw IllegalArgumentException("missing tensor $n")
            val hh = x.h ?: return x
            return Tensor(x.rows, x.cols, f = FloatArray(hh.size) { HourglassGguf.halfToFloat(hh[it]) })
        }
        fun blk(stage: String, i: Int): Block {
            fun w(n: String) = need("$stage.$i.$n")
            return Block(
                n1 = w("attn_norm.weight").f!!, n2 = w("ffn_norm.weight").f!!, qkv = w("attn_qkv.weight"),
                qn = w("attn_q_norm.weight").f!!, kn = w("attn_k_norm.weight").f!!, gate = w("attn_gate.weight"),
                o = w("attn_output.weight"), w1 = w("ffn_gate.weight"), w3 = w("ffn_up.weight"), w2 = w("ffn_down.weight"),
            )
        }
        pre = List(g.int(key("pre_block_count"))) { blk("pre", it) }
        mid = List(g.int(key("mid_block_count"))) { blk("mid", it) }
        post = List(g.int(key("post_block_count"))) { blk("post", it) }
        emb = need("token_embd.weight")
        pool = need("hg_pool.weight")
        up = need("hg_up.weight")
        nullChunk = need("hg_null_chunk").f!!
        norm = need("output_norm.weight").f!!
        head = need("output.weight")
        vocabSize = head.rows
        ff = pre[0].w1.rows
        @Suppress("UNCHECKED_CAST")
        val toks = g.kv["tokenizer.ggml.tokens"] as List<String>
        itos = Array(toks.size) { i -> if (i < 2) "" else if (toks[i] == "▁") " " else toks[i] }
        val m = HashMap<Int, Int>()
        for (i in 2 until itos.size) m[itos[i].codePointAt(0)] = i
        stoi = m
        eos = g.int("tokenizer.ggml.eos_token_id")
    }

    private class Block(
        val n1: FloatArray, val n2: FloatArray, val qkv: Tensor, val qn: FloatArray, val kn: FloatArray,
        val gate: Tensor, val o: Tensor, val w1: Tensor, val w3: Tensor, val w2: Tensor,
    )

    /** Rolling key/value cache of one block; [window] 0 means unbounded. */
    internal class Cache(val window: Int) {
        val k = ArrayDeque<FloatArray>()
        val v = ArrayDeque<FloatArray>()
        fun push(kk: FloatArray, vv: FloatArray) {
            k.addLast(kk); v.addLast(vv)
            if (window > 0 && k.size > window) { k.removeFirst(); v.removeFirst() }
        }
    }

    /** Decoding state of one stream: caches, the partial chunk, and private scratch space. */
    inner class State {
        var pos = 0
            internal set
        internal val preC = pre.map { Cache(window) }
        internal val midC = mid.map { Cache(0) }
        internal val postC = post.map { Cache(window) }
        internal val buf = ArrayList<FloatArray>(k)
        internal var lastZ: FloatArray? = null
        internal val sh = FloatArray(d)
        internal val qkv = FloatArray(3 * d)
        internal val y = FloatArray(d)
        internal val gt = FloatArray(d)
        internal val o = FloatArray(d)
        internal val fa = FloatArray(ff)
        internal val fb = FloatArray(ff)
        internal val cat = FloatArray(k * d)
        internal val upv = FloatArray(d)
        internal var sc = FloatArray(window + 1)
    }

    fun newState(): State = State()

    fun encode(text: String): IntArray {
        val out = ArrayList<Int>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out += stoi[cp] ?: 1
            i += Character.charCount(cp)
        }
        return out.toIntArray()
    }

    fun piece(id: Int): String = itos.getOrElse(id) { "" }

    /** Feeds one char id and returns fresh logits for the next char. */
    fun step(st: State, tok: Int): FloatArray {
        val p = st.pos
        val x = embedRow(tok)
        pre.forEachIndexed { i, b -> blockStep(st, b, x, p, st.preC[i]) }
        st.buf += x.copyOf()
        if (st.buf.size == k) {
            st.buf.forEachIndexed { i, b -> System.arraycopy(b, 0, st.cat, i * d, d) }
            val z = matvec(pool, st.cat, FloatArray(d))
            val j = (p + 1) / k - 1
            mid.forEachIndexed { i, b -> blockStep(st, b, z, j, st.midC[i]) }
            st.lastZ = z
            st.buf.clear()
        }
        matvec(up, st.lastZ ?: nullChunk, st.upv)
        for (i in 0 until d) x[i] += st.upv[i]
        post.forEachIndexed { i, b -> blockStep(st, b, x, p, st.postC[i]) }
        rms(x, norm, st.sh, 0, d)
        st.pos += 1
        return matvec(head, st.sh, FloatArray(vocabSize))
    }

    fun feed(st: State, ids: IntArray): FloatArray? {
        var lg: FloatArray? = null
        for (t in ids) lg = step(st, t)
        return lg
    }

    /** Decode settings; defaults are the evaluated ones from the model card. */
    data class Sampling(
        val maxNew: Int = 200,
        val temperature: Float = 0.8f,
        val topP: Float = 0.9f,
        val noRepeat: Int = 12,
        val cfg: Float = 0.5f,
        val negative: String = "س: \nج:",
        val seed: Long? = null,
    )

    /** Timing of one [generate] call. */
    data class Result(val text: String, val promptChars: Int, val prefillMs: Double, val genChars: Int, val genMs: Double)

    /**
     * Same decode as `modeling_hourglass.generate`: contrastive guidance against [Sampling.negative],
     * temperature, top-p, a 12-gram repeat block, pad/unk banned, EOS ("\n") stops. With cfg > 0 the
     * conditional and the unconditional stream step in parallel on two threads.
     * [onChar] returns false to stop early.
     */
    fun generate(prompt: String, o: Sampling = Sampling(), onChar: (String) -> Boolean = { true }): Result {
        val rnd = if (o.seed != null) java.util.Random(o.seed) else java.util.Random()
        var ids = encode(prompt)
        val keepN = contextLength - o.maxNew
        if (ids.size > keepN) ids = ids.copyOfRange(ids.size - keepN, ids.size)
        val t0 = System.nanoTime()
        val sc = newState()
        val su = if (o.cfg > 0f) newState() else null
        val neg = encode(o.negative)
        val ex = if (su != null) java.util.concurrent.Executors.newSingleThreadExecutor() else null
        try {
            val fu = ex?.submit<FloatArray> { feed(su!!, neg) }
            var lg = feed(sc, ids)!!
            var lu = fu?.get()
            val t1 = System.nanoTime()
            val gen = ArrayList<Int>()
            val seen = HashMap<List<Int>, HashSet<Int>>()
            val n = o.noRepeat
            val V = vocabSize
            val p = DoubleArray(V)
            for (it in 0 until o.maxNew) {
                val z = logSoftmax(lg)
                if (lu != null) {
                    val zu = logSoftmax(lu)
                    for (i in 0 until V) z[i] = z[i] + o.cfg * (z[i] - zu[i])
                }
                for (i in 0 until V) z[i] /= o.temperature
                z[0] = -1e9f; z[1] = -1e9f
                if (n > 0 && gen.size >= n - 1) {
                    val ban = seen[gen.subList(gen.size - n + 1, gen.size).toList()]
                    if (ban != null) {
                        val z2 = z.copyOf()
                        for (b in ban) z2[b] = -1e9f
                        if (z2.any { v -> v > -1e8f }) System.arraycopy(z2, 0, z, 0, V)
                    }
                }
                var mx = Float.NEGATIVE_INFINITY
                for (v in z) if (v > mx) mx = v
                var tot = 0.0
                for (i in 0 until V) { p[i] = exp((z[i] - mx).toDouble()); tot += p[i] }
                for (i in 0 until V) p[i] /= tot
                val idx = (0 until V).sortedByDescending { p[it] }
                var cum = 0.0
                val keep = ArrayList<Int>()
                for (i in idx) { if (cum > o.topP && keep.isNotEmpty()) break; keep += i; cum += p[i] }
                var r = rnd.nextDouble() * keep.sumOf { p[it] }
                var t = keep.last()
                for (i in keep) { r -= p[i]; if (r <= 0) { t = i; break } }
                if (t == eos) break
                gen += t
                if (n > 0 && gen.size >= n) {
                    seen.getOrPut(gen.subList(gen.size - n, gen.size - 1).toList()) { HashSet() } += t
                }
                if (!onChar(piece(t))) break
                val tok = t
                val fs = ex?.submit<FloatArray> { step(su!!, tok) }
                lg = step(sc, tok)
                lu = fs?.get()
            }
            val t2 = System.nanoTime()
            val text = gen.joinToString("") { piece(it) }.trim()
            return Result(text, ids.size, (t1 - t0) / 1e6, gen.size, (t2 - t1) / 1e6)
        } finally {
            ex?.shutdownNow()
        }
    }

    private fun logSoftmax(x: FloatArray): FloatArray {
        var mx = Float.NEGATIVE_INFINITY
        for (v in x) if (v > mx) mx = v
        var s = 0.0
        for (v in x) s += exp((v - mx).toDouble())
        val lz = (mx + kotlin.math.ln(s)).toFloat()
        return FloatArray(x.size) { x[it] - lz }
    }

    private fun embedRow(tok: Int): FloatArray {
        val c = emb.cols
        val x = FloatArray(c)
        val q = emb.q
        if (q != null) {
            val dd = emb.d!!
            for (i in 0 until c) { val idx = tok * c + i; x[i] = q[idx] * dd[idx shr 5] }
        } else {
            System.arraycopy(emb.f!!, tok * c, x, 0, c)
        }
        return x
    }

    private fun blockStep(st: State, b: Block, x: FloatArray, pos: Int, cache: Cache) {
        rms(x, b.n1, st.sh, 0, d)
        matvec(b.qkv, st.sh, st.qkv)
        val q = st.qkv // q is the first d values, used in place
        val kk = st.qkv.copyOfRange(d, 2 * d)
        val vv = st.qkv.copyOfRange(2 * d, 3 * d)
        for (j in 0 until h) {
            rmsInPlace(q, b.qn, j * hd, hd); rope(q, j * hd, pos)
            rmsInPlace(kk, b.kn, j * hd, hd); rope(kk, j * hd, pos)
        }
        cache.push(kk, vv)
        val n = cache.k.size
        if (st.sc.size < n) st.sc = FloatArray(n)
        val sc = st.sc
        val scale = 1f / sqrt(hd.toFloat())
        for (j in 0 until h) {
            val o = j * hd
            var mx = Float.NEGATIVE_INFINITY
            for (t in 0 until n) {
                val kt = cache.k[t]
                var acc = 0f
                for (i in 0 until hd) acc += q[o + i] * kt[o + i]
                sc[t] = acc * scale
                if (sc[t] > mx) mx = sc[t]
            }
            var z = 0f
            for (t in 0 until n) { sc[t] = exp(sc[t] - mx); z += sc[t] }
            for (i in 0 until hd) st.y[o + i] = 0f
            for (t in 0 until n) {
                val w = sc[t] / z
                val vt = cache.v[t]
                for (i in 0 until hd) st.y[o + i] += w * vt[o + i]
            }
        }
        matvec(b.gate, st.sh, st.gt)
        for (i in 0 until d) st.y[i] *= 1f / (1f + exp(-st.gt[i]))
        matvec(b.o, st.y, st.o)
        for (i in 0 until d) x[i] += st.o[i]
        rms(x, b.n2, st.sh, 0, d)
        matvec(b.w1, st.sh, st.fa)
        matvec(b.w3, st.sh, st.fb)
        for (i in 0 until ff) { val v = st.fa[i]; st.fa[i] = (v / (1f + exp(-v))) * st.fb[i] }
        matvec(b.w2, st.fa, st.o)
        for (i in 0 until d) x[i] += st.o[i]
    }

    private fun rms(x: FloatArray, w: FloatArray, out: FloatArray, off: Int, n: Int) {
        var s = 0f
        for (i in 0 until n) s += x[off + i] * x[off + i]
        val r = 1f / sqrt(s / n + eps)
        for (i in 0 until n) out[off + i] = w[i] * x[off + i] * r
    }

    private fun rmsInPlace(x: FloatArray, w: FloatArray, off: Int, n: Int) = rms(x, w, x, off, n)

    private fun rope(v: FloatArray, off: Int, pos: Int) {
        for (i in 0 until hd / 2) {
            val ang = pos * inv[i]
            val c = cos(ang)
            val s = sin(ang)
            val x1 = v[off + 2 * i]
            val x2 = v[off + 2 * i + 1]
            v[off + 2 * i] = x1 * c - x2 * s
            v[off + 2 * i + 1] = x1 * s + x2 * c
        }
    }

    private fun matvec(w: Tensor, x: FloatArray, out: FloatArray): FloatArray {
        val cols = w.cols
        val q = w.q
        if (q != null) {
            val dd = w.d!!
            val nb = cols / 32
            for (r in 0 until w.rows) {
                var acc = 0f
                var qo = r * cols
                val bo = r * nb
                for (bk in 0 until nb) {
                    var s = 0f
                    val xo = 32 * bk
                    for (i in 0 until 32) s += q[qo + i] * x[xo + i]
                    acc += dd[bo + bk] * s
                    qo += 32
                }
                out[r] = acc
            }
        } else {
            val f = w.f!!
            for (r in 0 until w.rows) {
                var acc = 0f
                val o = r * cols
                for (c in 0 until cols) acc += f[o + c] * x[c]
                out[r] = acc
            }
        }
        return out
    }
}
