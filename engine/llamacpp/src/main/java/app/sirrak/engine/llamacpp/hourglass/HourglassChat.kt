package app.sirrak.engine.llamacpp.hourglass

import java.io.File

/**
 * One loaded arabic-char-chat-28m: model, optional guard, and the decode defaults stored in the GGUF.
 * The engine keeps one of these instead of a llama.cpp handle when the file's architecture is
 * `hourglass-char`.
 */
class HourglassChat(val model: HourglassModel, val guard: CharGuard?, val defaults: HourglassModel.Sampling) {

    /** Prompt format the model was trained on; only the last finished exchange is kept as context. */
    fun promptText(previous: Pair<String, String>?, message: String): String {
        fun clean(s: String) = s.replace('\n', ' ').trim()
        val sb = StringBuilder()
        if (previous != null) {
            sb.append(USER).append(clean(previous.first)).append(BOT).append(' ').append(clean(previous.second)).append('\n')
        }
        sb.append(USER).append(clean(message)).append(BOT)
        return sb.toString()
    }

    companion object {
        const val USER = "س: "
        const val BOT = "\nج:"

        fun isHourglass(file: File): Boolean = HourglassGguf.peekArchitecture(file) == HourglassGguf.ARCH

        fun load(file: File): HourglassChat {
            val g = HourglassGguf.read(file)
            val model = HourglassModel(g)
            val p = "${HourglassGguf.ARCH}."
            fun f(k: String, d: Float) = (g.kv[p + k] as? Number)?.toFloat() ?: d
            fun i(k: String, d: Int) = (g.kv[p + k] as? Number)?.toInt() ?: d
            val base = HourglassModel.Sampling()
            val defaults = HourglassModel.Sampling(
                maxNew = i("decode.max_new", base.maxNew),
                temperature = f("decode.temperature", base.temperature),
                topP = f("decode.top_p", base.topP),
                noRepeat = i("decode.no_repeat_ngram", base.noRepeat),
                cfg = f("cfg_scale", base.cfg),
                negative = g.string(p + "decode.negative_prompt") ?: base.negative,
            )
            return HourglassChat(model, CharGuard.fromGguf(g), defaults)
        }
    }
}
