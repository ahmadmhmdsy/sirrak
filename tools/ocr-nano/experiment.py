# -*- coding: utf-8 -*-
"""Host experiment: arabic-ocr-nano ONNX pipeline (det + rec + CTC) on synthetic
Arabic pages, plus reference-number and tensor-contract capture for the Kotlin port.

This script is self-contained (numpy, Pillow, OpenCV, onnxruntime; no torch, no
Arabic reshaper) and re-implements the reference preprocessing, line-box
extraction and CTC decode. It was validated against the reference Python package
(see tools/ocr-nano/out/*.json and docs/82-ocr-nano-host-experiment.md).

Typical run from the repository root (Windows, PowerShell):

    python -X utf8 tools/ocr-nano/experiment.py --all --fixtures

Weights are expected under build/tmp/ocr-nano/arabic_ocr_nano/weights (download
step in docs/82), or pass --weights D:/path/to/weights.

Outputs:
  tools/ocr-nano/out/results.json          all runs: CER, timings, model IO
  tools/ocr-nano/out/reference_check.json  our port vs reference package text
  tools/ocr-nano/fixtures/page*.png        golden page images (PNG, grayscale)
  tools/ocr-nano/fixtures/ground_truth.json
  tools/ocr-nano/fixtures/det_logits_slice.json
  tools/ocr-nano/fixtures/rec_logits_slice.json

Licence note: the reference package is MIT; the weights are CC BY-SA 4.0
(ahmadsy/arabic-ocr-nano). Neither is redistributed here.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import sys
import time
import unicodedata
from pathlib import Path

import cv2
import numpy as np
import onnxruntime as ort
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_WEIGHTS = ROOT / "build" / "tmp" / "ocr-nano" / "arabic_ocr_nano" / "weights"
OUT_DIR = ROOT / "tools" / "ocr-nano" / "out"
PAGES_DIR = ROOT / "build" / "tmp" / "ocr-nano" / "work" / "pages"
FIX_DIR = ROOT / "tools" / "ocr-nano" / "fixtures"
FONT = Path("C:/Windows/Fonts/tahoma.ttf")
FONT2 = Path("C:/Windows/Fonts/segoeui.ttf")

# Official LFS sha256 values from the Hugging Face tree API (verified locally
# 2026-12-12): https://huggingface.co/api/models/ahmadsy/arabic-ocr-nano/tree/main?recursive=true
OFFICIAL_SHA256 = {
    "det.onnx": "3e94fd4676dfd9849d24218c6192a51cb5ddc0055899afea92c7bfcd7575a332",
    "det.int8.onnx": "d00b7007c2aad66b540df1993aca155d86d8205c996d1f66e9a833a7a80af458",
    "rec.onnx": "71117eb17bbd5a29ddf716b4aec1e9be3aa67d164a569b3c4e94aeeace5ed73f",
    "rec.int8.onnx": "8012e1a364d293f4f7b300ed0c1ced34fa7cea6d5e8bb6237a091406deff2e03",
}
ONNX = {"det_ckpt": "det.onnx", "rec_ckpt": "rec.onnx"}
ONNX_INT8 = {"det_ckpt": "det.int8.onnx", "rec_ckpt": "rec.int8.onnx"}

# ---------------------------------------------------------------------------
# 1. Charset (port of arabic_ocr_nano/charset.py + tashkeel_labels.py)
# ---------------------------------------------------------------------------
CLASS_NAMES = (
    "bare", "fatha", "damma", "kasra", "sukun",
    "fathatan", "dammatan", "kasratan",
    "shadda", "shadda_fatha", "shadda_damma", "shadda_kasra",
    "shadda_fathatan", "shadda_dammatan", "shadda_kasratan",
)
(C_BARE, C_FATHA, C_DAMMA, C_KASRA, C_SUKUN, C_FATHATAN, C_DAMMATAN,
 C_KASRATAN, C_SHADDA, C_SHADDA_FATHA, C_SHADDA_DAMMA, C_SHADDA_KASRA,
 C_SHADDA_FATHATAN, C_SHADDA_DAMMATAN, C_SHADDA_KASRATAN) = range(15)
N_MARKS = 15
FATHA, DAMMA, KASRA = "\u064e", "\u064f", "\u0650"
FATHATAN, DAMMATAN, KASRATAN = "\u064b", "\u064c", "\u064d"
SUKUN, SHADDA = "\u0652", "\u0651"
VOWELS = {FATHA: C_FATHA, DAMMA: C_DAMMA, KASRA: C_KASRA}
TANWIN = {FATHATAN: C_FATHATAN, DAMMATAN: C_DAMMATAN, KASRATAN: C_KASRATAN}
_CONSUMABLE = {FATHA, DAMMA, KASRA, FATHATAN, DAMMATAN, KASRATAN, SUKUN, SHADDA}
MARK_CHARS = {C_FATHA: FATHA, C_DAMMA: DAMMA, C_KASRA: KASRA, C_SUKUN: SUKUN,
              C_FATHATAN: FATHATAN, C_DAMMATAN: DAMMATAN, C_KASRATAN: KASRATAN,
              C_SHADDA: SHADDA}


def label_for_marks(marks):
    if not marks:
        return C_BARE
    if len(marks) == 1:
        m = marks[0]
        if m in VOWELS:
            return VOWELS[m]
        if m in TANWIN:
            return TANWIN[m]
        if m in (SUKUN, SHADDA):
            return {SUKUN: C_SUKUN, SHADDA: C_SHADDA}[m]
        raise ValueError("single non-vowel mark %r" % m)
    if len(marks) == 2:
        for a, b in ((marks[0], marks[1]), (marks[1], marks[0])):
            if a == SHADDA and b in VOWELS:
                return C_SHADDA + VOWELS[b]
            if a == SHADDA and b in TANWIN:
                return C_SHADDA_FATHATAN + (TANWIN[b] - C_FATHATAN)
    raise ValueError("invalid mark sequence %r" % (marks,))


def marks_for_label(label):
    if label == C_BARE:
        return ""
    if C_FATHA <= label <= C_SUKUN:
        return (FATHA, DAMMA, KASRA, SUKUN)[label - C_FATHA]
    if C_FATHATAN <= label <= C_KASRATAN:
        return (FATHATAN, DAMMATAN, KASRATAN)[label - C_FATHATAN]
    if label == C_SHADDA:
        return SHADDA
    if C_SHADDA_FATHA <= label <= C_SHADDA_KASRATAN:
        return unicodedata.normalize("NFC", SHADDA + (FATHA, DAMMA, KASRA, FATHATAN, DAMMATAN, KASRATAN)[label - C_SHADDA_FATHA])
    raise ValueError("bad label %d" % label)


ARABIC_BASE = set("ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي")
DIGITS = "0123456789٠١٢٣٤٥٦٧٨٩"
PUNCT = " .,:;!?()-«»\"'،؛؟/%"
LATIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
PUNCT2 = "+=&@*#[]_$"


def build_vocab():
    toks = ["<blank>"]
    for b in sorted(ARABIC_BASE):
        for m in range(N_MARKS):
            toks.append((b, m))
    for c in DIGITS + PUNCT + LATIN + PUNCT2:
        toks.append((c, None))
    return toks


VOCAB = build_vocab()
TOK_ID = {t: i for i, t in enumerate(VOCAB)}
LTR_ATOMS = set(DIGITS) | set("0123456789")


def clusters(text):
    """Split NFC text into (base, mark class) units (reference charset.clusters)."""
    text = unicodedata.normalize("NFC", text)
    out, i = [], 0
    while i < len(text):
        c = text[i]
        if c in ARABIC_BASE:
            j = i + 1
            while j < len(text) and text[j] in _CONSUMABLE:
                j += 1
            out.append((c, label_for_marks(tuple(text[i + 1:j]))))
            i = j
        elif c in DIGITS or c in PUNCT or c in LATIN or c in PUNCT2:
            out.append((c, None))
            i += 1
        else:
            raise ValueError("char outside charset %r" % c)
    return out


def _ltr_runs(chars):
    t = [unicodedata.bidirectional(c) or "ON" for c in chars]
    n = len(t)
    last = "R"
    for i in range(n):
        if t[i] in ("L", "R", "AL"):
            last = t[i]
        if t[i] == "EN" and last == "AL":
            t[i] = "AN"
        if t[i] == "AL":
            t[i] = "R"
    for i in range(1, n - 1):
        if t[i] == "ES" and t[i - 1] == t[i + 1] == "EN":
            t[i] = "EN"
        elif t[i] == "CS" and t[i - 1] == t[i + 1] and t[i - 1] in ("EN", "AN"):
            t[i] = t[i - 1]
    for i in range(n):
        if t[i] == "ET":
            j = i
            while j < n and t[j] == "ET":
                j += 1
            if (i > 0 and t[i - 1] == "EN") or (j < n and t[j] == "EN"):
                for k in range(i, j):
                    t[k] = "EN"
    t = ["ON" if x in ("ES", "ET", "CS") else x for x in t]
    last = "R"
    for i in range(n):
        if t[i] in ("L", "R"):
            last = t[i]
        if t[i] == "EN" and last == "L":
            t[i] = "L"
    strong = lambda x: "L" if x == "L" else ("R" if x in ("R", "EN", "AN") else None)
    i = 0
    while i < n:
        if strong(t[i]) is None:
            j = i
            while j < n and strong(t[j]) is None:
                j += 1
            a = strong(t[i - 1]) if i > 0 else "R"
            b = strong(t[j]) if j < n else "R"
            for k in range(i, j):
                t[k] = a if a == b else "R"
            i = j
        else:
            i += 1
    return [x in ("L", "EN", "AN") for x in t]


def to_scan_order(units):
    ltr = _ltr_runs([u[0][0] for u in units])
    out, run = [], []
    for u, l in zip(units, ltr):
        if l:
            run.append(u)
        else:
            out.extend(reversed(run)); run = []; out.append(u)
    out.extend(reversed(run))
    return out


def _rev_spans(units, spans):
    out = list(units)
    for i, j in spans:
        out[i:j + 1] = out[i:j + 1][::-1]
    return out


def from_scan_order(units):
    fast = to_scan_order(units)
    if to_scan_order(fast) == list(units):
        return fast
    y = list(units)
    t = [unicodedata.bidirectional(u[0][0]) or "ON" for u in y]
    strong = [x in ("L", "EN", "AN") for x in t]
    atoms, k = [], 0
    while k < len(y):
        if strong[k]:
            j = k
            while j + 1 < len(y) and strong[j + 1]:
                j += 1
            atoms.append((k, j)); k = j + 1
        else:
            k += 1
    segs, cur = [], []
    for at in atoms:
        if cur and any(t[q] in ("R", "AL") for q in range(cur[-1][1] + 1, at[0])):
            segs.append(cur); cur = []
        cur.append(at)
    if cur:
        segs.append(cur)
    x = list(y)
    for seg in segs:
        lo = seg[0][0]; hi = seg[-1][1]
        m = len(seg)
        if m > 12:
            continue
        for mask in range((1 << (m - 1)) - 1, -1, -1):
            spans, start = [], 0
            for g in range(m - 1):
                if mask >> g & 1:
                    spans.append((seg[start][0], seg[g][1])); start = g + 1
            spans.append((seg[start][0], seg[-1][1]))
            cand = x[:lo] + _rev_spans(y, spans)[lo:hi + 1] + x[hi + 1:]
            if to_scan_order(cand)[lo:hi + 1] == y[lo:hi + 1]:
                x = cand
                break
    return x


def units_to_text(units, bare=False):
    s = []
    for b, m in units:
        s.append(b if (m is None or bare) else b + marks_for_label(m))
    return unicodedata.normalize("NFC", "".join(s))


def vocab_json_agrees(vocab_path):
    """Check our built VOCAB against the release weights/vocab.json (642 tokens)."""
    vj = json.loads(Path(vocab_path).read_text(encoding="utf-8"))
    toks = vj["tokens"]
    if len(toks) != len(VOCAB):
        return False, "length %d != %d" % (len(toks), len(VOCAB))
    for i, (a, b) in enumerate(zip(toks, VOCAB)):
        if i == 0:
            want = "<blank>"
        else:
            want = [b[0], b[1]]
        if a != want:
            return False, "token %d: %r != %r" % (i, a, want)
    return True, "642 tokens identical"


# ---------------------------------------------------------------------------
# 2. Small helpers
# ---------------------------------------------------------------------------
def sha256_file(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def levenshtein(a, b):
    if len(a) < len(b):
        a, b = b, a
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return prev[-1]


MARK_SET = set(chr(c) for c in range(0x064B, 0x0660)) | {"\u0670"} | set(chr(c) for c in range(0x06D6, 0x06EE))


def strip_marks(s):
    return "".join(ch for ch in s if ch not in MARK_SET)


def cer(ref, hyp, bare=False):
    if bare:
        ref, hyp = strip_marks(ref), strip_marks(hyp)
    return levenshtein(ref, hyp) / max(1, len(ref))


def line_diff(ref_lines, hyp_lines, max_ops=12):
    """Compact per-line differences (for docs evidence; not used in scoring)."""
    import difflib
    out = []
    for i, (a, b) in enumerate(zip(ref_lines, hyp_lines)):
        if a == b:
            continue
        sm = difflib.SequenceMatcher(a=a, b=b, autojunk=False)
        ops = []
        for tag, i1, i2, j1, j2 in sm.get_opcodes():
            if tag != "equal":
                ops.append({"op": tag, "ref": a[i1:i2], "hyp": b[j1:j2]})
            if len(ops) >= max_ops:
                break
        out.append({"line": i, "ref": a, "hyp": b, "ops": ops})
    return out


def ocr_vocab_summary():
    return {
        "vocab_size": len(VOCAB),
        "blank_index": 0,
        "arabic_base_count": len(ARABIC_BASE),
        "marks_per_letter": N_MARKS,
        "tokens_after_blank": len(VOCAB) - 1,
        "first_tokens": [str(VOCAB[0])] + ["%s/%d" % (VOCAB[i][0], VOCAB[i][1]) for i in range(1, 6)],
        "last_tokens": [str(VOCAB[i]) for i in range(len(VOCAB) - 10, len(VOCAB))],
    }


# ---------------------------------------------------------------------------
# 3. Detector port (reference: arabic_ocr_nano/detector.py, frozen defaults)
# ---------------------------------------------------------------------------
CORE_RATIO, END_RATIO, IN_H = 0.4, 0.2, 1024


class DetectorPort:
    def __init__(self, path, in_h=IN_H, thr=0.5, thr_full=0.5, conf=0.8, min_h=0.5,
                 assign="max", reach=1.0, min_w=1.0, providers=("CPUExecutionProvider",)):
        self.sess = ort.InferenceSession(str(path), providers=list(providers))
        self.in_name = self.sess.get_inputs()[0].name
        self.out_name = self.sess.get_outputs()[0].name
        self.out = self.sess.get_outputs()[0].shape[1]
        if self.out != 2:
            raise SystemExit("detector output channels %r; this experiment needs the 2-channel Z4 model" % (self.out,))
        self.in_h, self.thr, self.thr_full = in_h, thr, thr_full
        self.conf, self.min_h, self.assign, self.reach, self.min_w = conf, min_h, assign, reach, min_w
        self.last_debug = {}

    def prob(self, gray, in_h=None):
        in_h = in_h or self.in_h
        H, W = gray.shape
        if W > 1.4 * H:  # wide single-line strips: pad below to page-like aspect
            gray = np.pad(gray, ((0, int(np.ceil(W / 1.4)) - H), (0, 0)), constant_values=int(np.median(gray)))
            H = gray.shape[0]
        r = in_h / H
        h, w = in_h, max(16, int(round(W * r)))
        x = cv2.resize(gray, (w, h), interpolation=cv2.INTER_AREA)
        x = np.pad(x, ((0, (-h) % 16), (0, (-w) % 16)), constant_values=255)
        inp = ((255 - x).astype(np.float32) / 255)[None, None]
        lg = self.sess.run([self.out_name], {self.in_name: inp})[0]
        self._last_inp = inp
        self.last_debug = {"input_shape": list(inp.shape), "raw_logits_shape": list(lg.shape),
                           "input_ink_mean": float(inp.mean()), "input_shape_padded_hw": [int(x.shape[0]), int(x.shape[1])],
                           "resize_ratio_r": float(r), "gray_shape": [int(gray.shape[0]), int(gray.shape[1])]}
        return (1 / (1 + np.exp(-lg[0]))).astype(np.float32), r

    def boxes(self, gray):
        P, r = self.prob(gray)
        return self._grown(gray, P, r)

    def _grown(self, gray, P, r):
        H, W = gray.shape
        s = 2 / r
        n, lab, st, _ = cv2.connectedComponentsWithStats((P[0] > self.thr).astype(np.uint8), connectivity=8)
        if n > 1 and (self.conf or self.min_h):
            mean = np.bincount(lab.ravel(), weights=P[0].ravel(), minlength=n) / np.maximum(1, st[:, 4])
            wide = st[1:][st[1:, 2] > 4 * st[1:, 3]]
            med = float(np.median(wide[:, 3])) if len(wide) else 0.0
            bad = (mean < self.conf) | (st[:, 3] < self.min_h * med)
            bad[0] = False
            lab[bad[lab]] = 0
        full = (P[1] > self.thr_full) | (lab > 0)
        lab = lab.astype(np.float32)
        k = np.ones((3, 3), np.uint8)
        for _ in range(64):
            grown = cv2.dilate(lab, k)
            add = (lab == 0) & full & (grown > 0)
            if not add.any():
                break
            lab[add] = grown[add]
        lab = lab.astype(np.int32)
        out = []
        for i in range(1, n):
            ys, xs = np.nonzero(lab == i)
            if len(xs) < 3:
                continue
            x0, x1, y0, y1 = xs.min() * s, (xs.max() + 1) * s, ys.min() * s, (ys.max() + 1) * s
            if x1 - x0 < self.min_w * (y1 - y0) and (y1 - y0) * (x1 - x0) < 4 * s * s * 9:
                continue
            out.append([max(0, int(x0)), max(0, int(y0)), min(W, int(x1)), min(H, int(y1))])
        return rows_of(out)


def rows_of(boxes):
    """Group boxes into text rows (top-down) and sort each row right-to-left."""
    boxes = sorted(boxes, key=lambda b: (b[1] + b[3]) / 2)
    rows = []
    for b in boxes:
        if rows and (b[1] + b[3]) / 2 < rows[-1][0]:
            rows[-1][1].append(b)
            rows[-1][0] = max(rows[-1][0], b[3] - 0.3 * (b[3] - b[1]))
        else:
            rows.append([b[3] - 0.3 * (b[3] - b[1]), [b]])
    return [sorted(r[1], key=lambda b: -b[2]) for r in rows]


# ---------------------------------------------------------------------------
# 4. Recogniser port (reference: arabic_ocr_nano/recognizer.py, Ours)
# ---------------------------------------------------------------------------
class RecognizerPort:
    def __init__(self, path, H=32, providers=("CPUExecutionProvider",)):
        self.sess = ort.InferenceSession(str(path), providers=list(providers))
        self.in_name = self.sess.get_inputs()[0].name
        self.out_name = self.sess.get_outputs()[0].name
        self.H = H
        self.last_debug = {}

    @staticmethod
    def _resize_h(im, H):
        w = max(8, int(round(im.shape[1] * H / im.shape[0])))
        return np.asarray(Image.fromarray(im).resize((w, H), Image.LANCZOS))

    def __call__(self, ims, bs=64, with_conf=True):
        out = []
        for s0 in range(0, len(ims), bs):
            rs = [self._resize_h(im, self.H) for im in ims[s0:s0 + bs]]
            ws = [r.shape[1] for r in rs]
            W = max(ws) + (-max(ws)) % 4
            x = np.zeros((len(rs), 1, self.H, W), np.uint8)
            for k, r in enumerate(rs):
                x[k, 0, :, :ws[k]] = 255 - r
            lg = self.sess.run([self.out_name], {self.in_name: x.astype(np.float32) / 255})[0]
            self.last_logits = lg
            p = lg.argmax(-1)
            pm = 1.0 / np.exp(lg - lg.max(-1, keepdims=True)).sum(-1) if with_conf else None
            self.last_debug = {"input_shape": list(x.shape), "logits_shape": list(lg.shape),
                               "widths": ws, "W": int(W)}
            for k, (row, w) in enumerate(zip(p, ws)):
                seq, cp, last = [], [], 0
                for f, t in enumerate(row[:w // 2]):
                    if t != 0 and t != last:
                        seq.append(int(t))
                        if with_conf:
                            cp.append(pm[k, f])
                    elif t != 0 and with_conf:
                        cp[-1] = max(cp[-1], pm[k, f])
                    last = t
                units = from_scan_order([VOCAB[t] for t in reversed(seq)])
                text = units_to_text(units)
                out.append((text, round(float(min(cp)), 4) if cp else 0.0) if with_conf else text)
        return out


# ---------------------------------------------------------------------------
# 5. Page pipeline port (reference: arabic_ocr_nano/pipeline.py)
# ---------------------------------------------------------------------------
def grow_v(rows, f):
    if f <= 0:
        return rows
    allb = [b for row in rows for b in row]
    out = []
    for row in rows:
        nr = []
        for (l, t, r, b) in row:
            h = b - t
            nt, nb = t - f * h, b + f * h
            for (l2, t2, r2, b2) in allb:
                if min(r, r2) - max(l, l2) <= 0 or (l2, t2, r2, b2) == (l, t, r, b):
                    continue
                if b2 <= t:
                    nt = max(nt, (b2 + t) / 2)
                elif t2 >= b:
                    nb = min(nb, (b + t2) / 2)
            nr.append((l, min(t, nt), r, max(b, nb)))
        out.append(nr)
    return out


def n_text_bands(gray):
    _, m = cv2.threshold(gray, 0, 1, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    prof = m.mean(1) > 0.01
    bands, y = [], 0
    while y < len(prof):
        if prof[y]:
            z = y
            while z < len(prof) and prof[z]:
                z += 1
            bands.append([y, z]); y = z
        else:
            y += 1
    if not bands:
        return 0
    hmax = max(b - a for a, b in bands)
    merged = [bands[0]]
    for a, b in bands[1:]:
        if a - merged[-1][1] < 0.25 * hmax:
            merged[-1][1] = b
        else:
            merged.append([a, b])
    hmax = max(b - a for a, b in merged)
    return sum(1 for a, b in merged if b - a >= 0.4 * hmax)


def _gutter(boxes, min_gap):
    iv = sorted((b[0], b[2]) for b in boxes)
    best, end = None, iv[0][1]
    for l, r in iv[1:]:
        if l - end >= min_gap and (best is None or l - end > best[1] - best[0]):
            best = (end, l)
        end = max(end, r)
    return None if best is None else (best[0] + best[1]) / 2


def _hchunks(boxes):
    bs = sorted(boxes, key=lambda b: b[1])
    out, cur, bottom = [], [bs[0]], bs[0][3]
    for b in bs[1:]:
        if b[1] >= bottom:
            out.append(cur); cur = [b]
        else:
            cur.append(b)
        bottom = max(bottom, b[3])
    out.append(cur)
    return out


def _leaf_rows(boxes):
    rows = []
    for b in sorted(boxes, key=lambda b: (b[1] + b[3]) / 2):
        if rows:
            r = rows[-1]
            t, bt = min(x[1] for x in r), max(x[3] for x in r)
            if min(bt, b[3]) - max(t, b[1]) > 0.5 * min(bt - t, b[3] - b[1]):
                r.append(b); continue
        rows.append([b])
    return [sorted(r, key=lambda b: -(b[0] + b[2])) for r in rows]


def _is_verse(right, left, max_w, ratio=0.8, max_gap=3.5, min_pair=0.5):
    if min(len(right), len(left)) < 3:
        return False
    h = float(np.median([b[3] - b[1] for b in right + left]))
    rw = float(np.median([b[2] - b[0] for b in right]))
    lw = float(np.median([b[2] - b[0] for b in left]))
    gap = min(b[0] for b in right) - max(b[2] for b in left)
    if max(rw, lw) > max_w * h or min(rw, lw) < ratio * max(rw, lw) or gap > max_gap * h:
        return False
    a, o = (right, left) if len(right) <= len(left) else (left, right)
    hit = sum(any(abs((y[1] + y[3]) / 2 - (x[1] + x[3]) / 2) < 0.25 * (x[3] - x[1]) for y in o) for x in a)
    return hit / len(a) >= min_pair


def _is_table(right, left, max_w, min_pair=0.7):
    h = float(np.median([b[3] - b[1] for b in right + left]))
    if max(float(np.median([b[2] - b[0] for b in s])) for s in (right, left)) > max_w * h:
        return False
    a, o = (right, left) if len(right) <= len(left) else (left, right)
    hit = sum(any(min(x[3], y[3]) - max(x[1], y[1]) > 0.3 * min(x[3] - x[1], y[3] - y[1]) for y in o) for x in a)
    return hit / len(a) >= min_pair


def reading_order(rows, min_gap, verse_w=9.0, verse_ratio=0.8, verse_gap=3.5, table_w=0.0, table_pair=0.7):
    boxes = [tuple(b) for r in rows for b in r]
    if not boxes:
        return []
    rid = {}
    for i, r in enumerate(rows):
        for j, b in enumerate(r):
            rid.setdefault(tuple(b), (i, j))

    def det_rows(bx):
        g = {}
        for b in sorted(bx, key=lambda b: rid[b]):
            g.setdefault(rid[b][0], []).append(b)
        return [g[k] for k in sorted(g)]

    def order(bx, depth=0):
        if len(bx) <= 1 or depth > 40:
            return det_rows(bx)
        g = _gutter(bx, min_gap)
        if g is not None:
            right = [b for b in bx if (b[0] + b[2]) / 2 >= g]
            left = [b for b in bx if (b[0] + b[2]) / 2 < g]
            if right and left:
                if (table_w and _is_table(right, left, table_w, table_pair)) or \
                        (verse_w and _is_verse(right, left, verse_w, verse_ratio, verse_gap)):
                    return _leaf_rows(bx)
                return order(right, depth + 1) + order(left, depth + 1)
        ch = _hchunks(bx)
        if len(ch) == 1:
            return det_rows(bx)
        out, grp = [], []
        for c in ch:
            if grp and _gutter(grp, min_gap) is not None and _gutter(grp + c, min_gap) is not None:
                grp = grp + c
            else:
                if grp:
                    out += order(grp, depth + 1) if _gutter(grp, min_gap) is not None else det_rows(grp)
                grp = list(c)
        out += order(grp, depth + 1) if _gutter(grp, min_gap) is not None else det_rows(grp)
        return out

    return order(boxes)


def tighten(gray, rows, on=True):
    if not on:
        return rows
    H, W = gray.shape
    out = []
    for row in rows:
        nr = []
        for (l, t, r, b) in row:
            y0, y1, x0, x1 = max(0, int(t)), min(H, int(b)), max(0, int(l)), min(W, int(r))
            c = gray[y0:y1, x0:x1]
            if c.size == 0 or y1 - y0 < 6:
                nr.append((l, t, r, b)); continue
            _, m = cv2.threshold(c, 0, 1, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
            ys = np.nonzero(m.sum(1) >= max(2, 0.004 * (x1 - x0)))[0]
            nr.append((l, y0 + ys[0], r, y0 + ys[-1] + 1) if len(ys) else (l, t, r, b))
        out.append(nr)
    return out


def crop_boxes(gray, boxes, my, mx):
    H, W = gray.shape
    out = []
    for bx in boxes:
        l, t, r, b = bx
        h = b - t
        y0, y1 = max(0, int(t - my * h)), min(H, int(b + my * h))
        x0, x1 = max(0, int(l - mx * h)), min(W, int(r + mx * h))
        if y1 - y0 >= 6 and x1 - x0 >= 6:
            out.append((bx, np.ascontiguousarray(gray[y0:y1, x0:x1])))
    return out


class PageOcrPort:
    """Frozen v0.1.1 defaults: finder=ourdet, recogniser=ours, order=rules."""

    def __init__(self, det, rec):
        self.det, self.rec = det, rec
        self.strip_aspect, self.tight, self.strip_tight = 4.0, True, True
        self.columns, self.verse_w, self.verse_ratio, self.verse_gap = 1.0, 11.0, 0.0, 3.5
        self.table_w, self.table_pair, self.gv, self.my, self.mx = 8.0, 0.7, 0.0, 0.0, 0.0
        self.auto_invert = True
        self.last_rows = None
        self.last_timing = {}

    def prep(self, gray):
        gray = np.asarray(gray, dtype=np.uint8)
        if self.auto_invert and np.median(gray) < 128:
            gray = 255 - gray
        return gray

    def rows(self, gray):
        gray = self.prep(gray)
        H, W = gray.shape
        if self.strip_aspect and W >= self.strip_aspect * H and n_text_bands(gray) <= 1:
            rows = tighten(gray, [[(0, 0, W, H)]], self.tight and self.strip_tight)
        else:
            rows = self.det.boxes(gray)
            rows = tighten(gray, grow_v(rows, self.gv), self.tight)
            if self.columns and rows:
                hs = [b[3] - b[1] for r in rows for b in r]
                rows = reading_order(rows, self.columns * float(np.median(hs)), self.verse_w,
                                     self.verse_ratio, self.verse_gap, self.table_w, self.table_pair)
        self.last_rows = rows
        return rows

    def page(self, gray):
        gray = self.prep(gray)
        t0 = time.perf_counter()
        page_rows = self.rows(gray)
        t1 = time.perf_counter()
        lines, out, confs = [], [], []
        for i, row in enumerate(page_rows):
            bc = crop_boxes(gray, row, self.my, self.mx)
            res = self.rec([c for _, c in bc], with_conf=True) if bc else []
            texts = [t for t, _ in res]
            confs += [c for _, c in res]
            lines += [(i, tuple(int(v) for v in bx), t) for (bx, _), t in zip(bc, texts)]
            out.append(" ".join(texts))
        t2 = time.perf_counter()
        self.last_timing = {"detect_s": round(t1 - t0, 4), "recognize_s": round(t2 - t1, 4)}
        return {"text": "\n".join(out), "lines": lines, "confidences": confs}


# ---------------------------------------------------------------------------
# 6. Synthetic pages (PIL + Raqm shaping; direction/language needed for correct
#    Arabic joining; Pillow on this host reports raqm=True)
# ---------------------------------------------------------------------------
def wrap_lines(draw, text, font, max_w):
    words = text.split()
    lines, cur = [], ""
    for w in words:
        cand = (cur + " " + w).strip()
        if not cur or draw.textlength(cand, font=font, direction="rtl", language="ar") <= max_w:
            cur = cand
        else:
            lines.append(cur)
            cur = w
    if cur:
        lines.append(cur)
    return lines


PAGE_SPECS = [
    {
        "name": "page1_single_column",
        "width": 1240, "height": 1754, "font": "tahoma.ttf", "size": 46,
        "margin_x": 90, "margin_y": 110, "line_gap": 60,
        "paragraphs": [
            "يعمل تطبيق سرّك دون اتصال بالإنترنت، ويحفظ بياناتك على جهازك وحده.",
            "التعرف الضوئي على الحروف العربية يمكّنك من تحويل صفحات الكتب والمستندات إلى نص قابل للبحث.",
            "جرّب تصوير صفحة واضحة، ثم انتظر قليلا حتى تظهر النتيجة على الشاشة.",
            "المكتبة الرقمية تجمع المستندات المسوّرة في مكان واحد، ويمكنك حذف أي منها متى شئت.",
            "شكرا لاستخدامكم تطبيق سرّك.",
        ],
    },
    {
        "name": "page2_digits_punctuation",
        "width": 1240, "height": 1754, "font": "segoeui.ttf", "size": 42,
        "margin_x": 100, "margin_y": 100, "line_gap": 66,
        "paragraphs": [
            "العدد 2026 والتاريخ 12/12، والوقت 09:30 صباحا.",
            "الأسعار: 150 دينارا (خصم 20%)، والكمية 35 قطعة.",
            "اتصل بالدعم على الرقم 07701234567 من الساعة 9:00 حتى 17:00.",
            "الملف PDF بحجم 5 MB، والنسخة الاحتياطية 1.4 GB.",
            "هل وصلت الرسالة؟ نعم، وصلت!",
            "استخدم الأقواس (كذا) والعلامات: «نص مقتبس» ثم انتهى.",
        ],
    },
    {
        "name": "page3_mixed_latin",
        "width": 1200, "height": 1600, "font": "tahoma.ttf", "size": 44,
        "margin_x": 80, "margin_y": 90, "line_gap": 62,
        "paragraphs": [
            "متاح الآن على Google Play و App Store.",
            "الإصدار 2.2.0 من تطبيق سرّك يدعم OCR العربي على الجهاز.",
            "الموديل ONNX بحجم 3.7 MB لكل مكوّن.",
            "التقييم 4.8 من 5 بناء على 1200 مراجعة.",
            "العلم نور والجهل ظلام.",
        ],
    },
]


def render_pages(out_dir, font_dir=None, only=None):
    out_dir.mkdir(parents=True, exist_ok=True)
    made = []
    for spec in PAGE_SPECS:
        if only and spec["name"] not in only:
            continue
        font_path = (Path(font_dir) / spec["font"]) if font_dir else (FONT if spec["font"] == "tahoma.ttf" else FONT2)
        if not font_path.exists():
            font_path = FONT
        img = Image.new("L", (spec["width"], spec["height"]), 255)
        d = ImageDraw.Draw(img)
        font = ImageFont.truetype(str(font_path), spec["size"])
        max_w = spec["width"] - 2 * spec["margin_x"]
        lines = []
        y = spec["margin_y"]
        for para in spec["paragraphs"]:
            for ln in wrap_lines(d, para, font, max_w):
                d.text((spec["width"] - spec["margin_x"], y), ln, font=font, fill=20,
                       direction="rtl", language="ar", anchor="ra")
                lines.append(ln)
                y += spec["size"] + spec["line_gap"]
            y += int(spec["line_gap"] * 0.6)
        p = out_dir / (spec["name"] + ".png")
        img.save(p, optimize=True)
        made.append({"name": spec["name"], "path": str(p), "width": spec["width"], "height": spec["height"],
                     "font": str(font_path), "font_size": spec["size"], "lines": lines,
                     "text": "\n".join(lines), "bytes": p.stat().st_size})
        print("rendered %-24s %5dx%-5d %6d B, %2d lines" % (spec["name"], spec["width"], spec["height"], p.stat().st_size, len(lines)))
    return made


# ---------------------------------------------------------------------------
# 7. Model IO / opset
# ---------------------------------------------------------------------------
def describe_model(path):
    sess = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    def shape_of(t):
        return [d if isinstance(d, int) else str(d) for d in t.shape]
    info = {
        "file": Path(path).name, "bytes": Path(path).stat().st_size,
        "sha256": sha256_file(path),
        "inputs": [{"name": t.name, "dtype": t.type, "shape": shape_of(t)} for t in sess.get_inputs()],
        "outputs": [{"name": t.name, "dtype": t.type, "shape": shape_of(t)} for t in sess.get_outputs()],
        "providers": sess.get_providers(),
    }
    try:
        import onnx
        m = onnx.load(str(path), load_external_data=False)
        info["opset"] = [[o.domain or "ai.onnx", o.version] for o in m.opset_import]
        info["producer"] = "%s %s" % (m.producer_name, m.producer_version)
        info["ir_version"] = m.ir_version
        info["node_count"] = len(m.graph.node)
        ops = {}
        for n in m.graph.node:
            ops[n.op_type] = ops.get(n.op_type, 0) + 1
        info["op_types"] = sorted(ops.items(), key=lambda kv: -kv[1])
    except Exception as exc:  # onnx is optional; opset is documentation only
        info["opset_note"] = "onnx package unavailable: %s" % exc
    return info


# ---------------------------------------------------------------------------
# 8. Runs and fixtures
# ---------------------------------------------------------------------------
def run_page(det, rec, gray, reps=2):
    page = PageOcrPort(det, rec)
    times = []
    res = None
    for k in range(reps + 1):  # first pass is warm-up
        t0 = time.perf_counter()
        res = page.page(gray)
        t1 = time.perf_counter()
        if k > 0:
            times.append(t1 - t0)
    rows = page.last_rows or []
    return res, rows, times, page.last_timing


def run_variant(pages, variant, weights, reps):
    det_info = describe_model(weights / variant["det"])
    rec_info = describe_model(weights / variant["rec"])
    det = DetectorPort(weights / variant["det"])
    rec = RecognizerPort(weights / variant["rec"])
    result = {"variant": variant["name"], "det_model": det_info, "rec_model": rec_info, "pages": []}
    for pg in pages:
        gray = np.asarray(Image.open(pg["path"]).convert("L"))
        res, rows, times, page_timing = run_page(det, rec, gray, reps=reps)
        ref = pg["text"]
        hyp = res["text"]
        entry = {
            "page": pg["name"],
            "page_bytes": pg["bytes"],
            "gt_lines": len(pg["lines"]),
            "det_rows": len(rows),
            "det_boxes": sum(len(r) for r in rows),
            "cer_raw": round(cer(ref, hyp), 5),
            "cer_bare": round(cer(ref, hyp, bare=True), 5),
            "line_exact_matches": sum(1 for a, b in zip(pg["lines"], hyp.split("\n")) if strip_marks(a) == strip_marks(b)),
            "text": hyp,
            "line_texts": [t for _, _, t in res["lines"]],
            "confidences": [c for c in res["confidences"]],
            "line_diffs": line_diff(pg["lines"], hyp.split("\n")),
            "timing_s": {
                "page_median": round(float(np.median(times)), 4),
                "page_all": [round(t, 4) for t in times],
                "detect_s": page_timing.get("detect_s"),
                "recognize_s": page_timing.get("recognize_s"),
            },
        }
        result["pages"].append(entry)
        print("  %-6s %-24s CER %6.2f%% bare %6.2f%%  rows %2d boxes %2d  %5.3f s" % (
            variant["name"], pg["name"], entry["cer_raw"] * 100, entry["cer_bare"] * 100,
            entry["det_rows"], entry["det_boxes"], entry["timing_s"]["page_median"]))
    return result


def int8_delta(pages, weights, page_index=0):
    """Numeric fp32-vs-int8 delta on the same preprocessed inputs (page 1)."""
    fp_det, fp_rec = DetectorPort(weights / "det.onnx"), RecognizerPort(weights / "rec.onnx")
    q_det, q_rec = DetectorPort(weights / "det.int8.onnx"), RecognizerPort(weights / "rec.int8.onnx")
    gray = np.asarray(Image.open(pages[page_index]["path"]).convert("L"))
    fp_det.prob(gray)
    P_fp = 1 / (1 + np.exp(-fp_det.sess.run([fp_det.out_name], {fp_det.in_name: fp_det._last_inp})[0][0]))
    q_det.prob(gray)
    P_q = 1 / (1 + np.exp(-q_det.sess.run([q_det.out_name], {q_det.in_name: q_det._last_inp})[0][0]))
    out = {"page": pages[page_index]["name"]}
    if P_fp.shape == P_q.shape:
        d = np.abs(P_fp.astype(np.float64) - P_q.astype(np.float64))
        out["det_prob_delta"] = {"abs_mean": round(float(d.mean()), 7), "abs_max": round(float(d.max()), 7),
                                 "shape": list(P_fp.shape), "channel0_abs_mean": round(float(d[0].mean()), 7)}
    rows_fp, rows_q = fp_det.boxes(gray), q_det.boxes(gray)
    deltas = []
    if len(rows_fp) == len(rows_q):
        for ra, rb in zip(rows_fp, rows_q):
            if len(ra) == len(rb):
                deltas += [max(abs(x - y) for x, y in zip(a, b)) for a, b in zip(ra, rb)]
    changed = sum(1 for ra, rb in zip(rows_fp, rows_q) for a, b in zip(ra, rb) if a != b) if len(rows_fp) == len(rows_q) else None
    out.update({"det_boxes_equal": rows_fp == rows_q,
                "det_box_count_fp32": sum(len(r) for r in rows_fp),
                "det_box_count_int8": sum(len(r) for r in rows_q),
                "det_rows_fp32": len(rows_fp), "det_rows_int8": len(rows_q),
                "det_boxes_changed": changed,
                "det_box_coord_max_delta_px": (max(deltas) if deltas else None),
                "det_box_coord_mean_delta_px": (round(float(np.mean(deltas)), 3) if deltas else None)})
    page = PageOcrPort(fp_det, fp_rec)
    p_rows = page.rows(gray)
    crops = [c for row in p_rows[:1] for _, c in crop_boxes(page.prep(gray), row, 0.0, 0.0)]
    if crops:
        t_fp = fp_rec(crops, with_conf=True)
        lg_fp = fp_rec.last_logits
        t_q = q_rec(crops, with_conf=True)
        lg_q = q_rec.last_logits
        same_shape = lg_fp.shape == lg_q.shape
        out["rec"] = {"input_shape": list(fp_rec.last_debug["input_shape"]),
                      "logits_shape": list(lg_fp.shape),
                      "text_equal": [a for a, _ in t_fp] == [a for a, _ in t_q],
                      "first_line_fp32": t_fp[0][0] if t_fp else None,
                      "first_line_int8": t_q[0][0] if t_q else None}
        if same_shape:
            d = np.abs(lg_fp.astype(np.float64) - lg_q.astype(np.float64))
            agree = float((lg_fp.argmax(-1) == lg_q.argmax(-1)).mean())
            out["rec"].update({"logits_abs_mean": round(float(d.mean()), 5),
                               "logits_abs_max": round(float(d.max()), 4),
                               "argmax_agreement": round(agree, 6)})
    # Degraded-page probe (clean synthetic pages are friendly to int8; a mild
    # blur + deterministic grain shows where quantization starts to matter).
    rng = np.random.default_rng(0)
    deg = cv2.GaussianBlur(gray, (3, 3), 0.8).astype(np.int16)
    deg = np.clip(deg + rng.normal(0, 4.0, gray.shape), 0, 255).astype(np.uint8)
    fp_page = PageOcrPort(fp_det, fp_rec).page(deg)
    q_page = PageOcrPort(q_det, q_rec).page(deg)
    gt = pages[page_index]["text"]
    out["degraded_probe"] = {
        "transform": "GaussianBlur k=3 sigma=0.8 + deterministic N(0,4) grain (seed 0)",
        "text_equal_fp32_vs_int8": fp_page["text"] == q_page["text"],
        "cer_fp32": round(cer(gt, fp_page["text"]), 5),
        "cer_int8": round(cer(gt, q_page["text"]), 5),
        "lines_fp32": len(fp_page["lines"]), "lines_int8": len(q_page["lines"]),
        "text_fp32": fp_page["text"], "text_int8": q_page["text"],
    }
    return out


def dump_float_slice(arr, rows, cols, rnd=6):
    return [[round(float(v), rnd) for v in row[:cols]] for row in arr[:rows]]


def make_fixtures(pages, weights, reps=1):
    FIX_DIR.mkdir(parents=True, exist_ok=True)
    copies = []
    for pg in pages[:3]:
        dst = FIX_DIR / (pg["name"] + ".png")
        Image.open(pg["path"]).save(dst, optimize=True)
        copies.append(dict(pg, fixture=str(dst.relative_to(ROOT)).replace("\\", "/"), fixture_bytes=dst.stat().st_size))
    gt = {"note": "Synthetic clean Arabic pages rendered with PIL/Raqm. Ground truth is the logical (not visual) Arabic text, one line per rendered line.",
          "generated_by": "tools/ocr-nano/experiment.py --fixtures",
          "pages": [{"file": c["fixture"], "width": c["width"], "height": c["height"],
                     "font": Path(c["font"]).name, "font_size": c["font_size"],
                     "lines": c["lines"], "text": c["text"], "bytes": c["fixture_bytes"]} for c in copies]}
    (FIX_DIR / "ground_truth.json").write_text(json.dumps(gt, ensure_ascii=False, indent=1), encoding="utf-8")

    det = DetectorPort(weights / "det.onnx")
    rec = RecognizerPort(weights / "rec.onnx")
    gray = np.asarray(Image.open(copies[0]["path"]).convert("L"))
    x = gray
    # reconstruct the exact input the detector saw (reference detector.prob logic)
    H, W = x.shape
    r_in = 1024 / H
    h, w = 1024, max(16, int(round(W * r_in)))
    xr = cv2.resize(x, (w, h), interpolation=cv2.INTER_AREA)
    xr = np.pad(xr, ((0, (-h) % 16), (0, (-w) % 16)), constant_values=255)
    inp = ((255 - xr).astype(np.float32) / 255)[None, None]
    raw = det.sess.run([det.out_name], {det.in_name: inp})[0][0]
    det_fixture = {
        "note": "Genuine detector tensors for Kotlin port tests. input is the exact preprocessed tensor (ink=1); raw_logits are pre-sigmoid. Regenerate with: python -X utf8 tools/ocr-nano/experiment.py --fixtures",
        "model": "det.onnx", "model_sha256": OFFICIAL_SHA256["det.onnx"], "page": copies[0]["fixture"],
        "preprocess": {
            "gray_shape_hw": list(x.shape), "in_h": 1024, "resize_ratio_r": round(float(r_in), 8),
            "padded_input_hw": [int(inp.shape[2]), int(inp.shape[3])],
            "ink_encoding": "(255 - gray) / 255; paper=0.0, ink=1.0; right/bottom pad gray 255 -> 0.0; INTER_AREA; H=1024 then pad H,W to multiple of 16",
        },
        "input_shape": list(inp.shape),
        "raw_logits_shape": list(raw.shape),
        "raw_logits_ch0_rows0_3_cols0_7": dump_float_slice(raw[0], 4, 8),
        "raw_logits_ch1_rows0_3_cols0_7": dump_float_slice(raw[1], 4, 8),
        "sigmoid_ch0_rows0_3_cols0_7": dump_float_slice(1 / (1 + np.exp(-raw[0].astype(np.float64))), 4, 8),
        "expected_boxes_rows": [[[int(v) for v in bx] for bx in row] for row in det.boxes(gray)],
        "expected_box_count": sum(len(row) for row in det.boxes(gray)),
    }
    (FIX_DIR / "det_logits_slice.json").write_text(json.dumps(det_fixture, ensure_ascii=False, indent=1), encoding="utf-8")

    # recogniser fixture from the first detected row of page1
    page = PageOcrPort(det, rec)
    rows = page.rows(gray)
    crops = [c for row in rows for _, c in crop_boxes(page.prep(gray), row, 0.0, 0.0)]
    rec(crops, with_conf=True)
    dbg = rec.last_debug
    xin = np.zeros((len(crops), 1, 32, dbg["W"]), np.uint8)
    # rebuild the exact batch (same code path) to capture raw logits
    rs = [RecognizerPort._resize_h(im, 32) for im in crops]
    ws = [r.shape[1] for r in rs]
    Wb = max(ws) + (-max(ws)) % 4
    xin = np.zeros((len(rs), 1, 32, Wb), np.uint8)
    for k, rr in enumerate(rs):
        xin[k, 0, :, :ws[k]] = 255 - rr
    raw_rec = rec.sess.run([rec.out_name], {rec.in_name: xin.astype(np.float32) / 255})[0]
    first = raw_rec[0]
    top = np.argsort(-first, axis=-1)[:, :3]
    rec_fixture = {
        "note": "Genuine recogniser tensors for Kotlin port tests: batch of all page-1 line crops. Frames are model output order (left-to-right image columns); the reference decoder reverses them and applies from_scan_order. Regenerate with: python -X utf8 tools/ocr-nano/experiment.py --fixtures",
        "model": "rec.onnx", "model_sha256": OFFICIAL_SHA256["rec.onnx"], "page": copies[0]["fixture"],
        "input_shape": list(xin.shape), "line_widths_px": ws, "batch_width_px": int(Wb),
        "ink_encoding": "crop resized to H=32 (LANCZOS), x = 255 - gray (ink=255), float32/255; padding after the line is 0.0",
        "logits_shape": list(raw_rec.shape),
        "expected_page_text": PageOcrPort(det, rec).page(gray)["text"],
        "first_line": {
            "text": rec(crops, with_conf=False)[0] if crops else None,
            "frames": int(first.shape[0]),
            "argmax_ids": [int(v) for v in first.argmax(-1)],
            "top3_per_frame_first_40": [
                {"frame": f, "top": [{"id": int(top[f, j]), "logit": round(float(first[f, top[f, j]]), 5)} for j in range(3)]}
                for f in range(min(40, first.shape[0]))
            ],
        },
        "vocab": ocr_vocab_summary(),
    }
    (FIX_DIR / "rec_logits_slice.json").write_text(json.dumps(rec_fixture, ensure_ascii=False, indent=1), encoding="utf-8")

    total = sum(f.stat().st_size for f in FIX_DIR.iterdir() if f.is_file())
    print("fixtures written: %d files, %.1f KB total" % (len(list(FIX_DIR.iterdir())), total / 1024.0))
    return {"files": [str(f.relative_to(ROOT)).replace("\\", "/") for f in sorted(FIX_DIR.iterdir())], "bytes": total}


def compare_reference(pages, weights):
    """Run the downloaded reference package on the same pages and compare text.

    This is the fidelity check for the port: every box, frame and decode decision
    must match, otherwise the measured CER would not describe the reference model.
    """
    sys.path.insert(0, str(weights / ".." / ".."))  # build/tmp/ocr-nano contains arabic_ocr_nano/
    try:
        from arabic_ocr_nano import Pipeline, Config, ONNX as REF_ONNX, ONNX_INT8 as REF_ONNX_INT8
    except Exception as exc:
        return {"available": False, "error": repr(exc)}
    out = {"available": True, "variants": []}
    for variant in ({"name": "fp32", "cfg": REF_ONNX, "det": "det.onnx", "rec": "rec.onnx"},
                    {"name": "int8", "cfg": REF_ONNX_INT8, "det": "det.int8.onnx", "rec": "rec.int8.onnx"}):
        ref = Pipeline(Config(**variant["cfg"], device="cpu"))
        ours = PageOcrPort(DetectorPort(weights / variant["det"]), RecognizerPort(weights / variant["rec"]))
        vout = {"variant": variant["name"], "pages": []}
        for pg in pages:
            gray = np.asarray(Image.open(pg["path"]).convert("L"))
            t0 = time.perf_counter()
            r = ref.page(gray)
            t_ref = time.perf_counter() - t0
            o = ours.page(gray)
            vout["pages"].append({
                "page": pg["name"],
                "text_equal": r.text == o["text"],
                "reference_time_s": round(t_ref, 4),
                "reference_text": r.text,
                "port_text": o["text"],
                "reference_lines": [list(x) for x in r.lines],
            })
            print("  reference %-5s %-24s text_equal=%s ref_time=%.3fs" % (variant["name"], pg["name"], r.text == o["text"], t_ref))
        out["variants"].append(vout)
    out["all_equal"] = all(p["text_equal"] for v in out["variants"] for p in v["pages"])
    return out


# ---------------------------------------------------------------------------
# 9. Main
# ---------------------------------------------------------------------------
def main(argv=None):
    ap = argparse.ArgumentParser(description="arabic-ocr-nano ONNX host experiment")
    ap.add_argument("--weights", type=Path, default=DEFAULT_WEIGHTS)
    ap.add_argument("--out", type=Path, default=OUT_DIR)
    ap.add_argument("--reps", type=int, default=2, help="measured repetitions per page (plus one warm-up)")
    ap.add_argument("--all", action="store_true", help="generate pages, run fp32+int8, fixtures, reference check")
    ap.add_argument("--gen-only", action="store_true")
    ap.add_argument("--fixtures", action="store_true")
    ap.add_argument("--compare-reference", action="store_true")
    ap.add_argument("--skip-int8", action="store_true")
    a = ap.parse_args(argv)

    if not a.weights.is_dir():
        raise SystemExit("weights dir not found: %s (see docs/82 for the download commands)" % a.weights)
    a.out.mkdir(parents=True, exist_ok=True)

    # weights verification against the HF LFS sha256 values
    verification = {}
    for name, want in OFFICIAL_SHA256.items():
        p = a.weights / name
        got = sha256_file(p) if p.exists() else None
        verification[name] = {"bytes": p.stat().st_size if p.exists() else None, "sha256": got,
                              "official_sha256": want, "match": got == want}
    print("weights:")
    for k, v in verification.items():
        print("  %-15s %10s B  %s  %s" % (k, v["bytes"], "OK" if v["match"] else "MISMATCH", v["sha256"]))
    vocab_ok, vocab_note = vocab_json_agrees(a.weights / "vocab.json")
    print("  vocab.json       %s  (%s)" % ("OK" if vocab_ok else "MISMATCH", vocab_note))

    pages = render_pages(PAGES_DIR)
    if a.gen_only:
        return 0

    results = {"weights_dir": str(a.weights), "official_sha256": OFFICIAL_SHA256,
               "weights_verified": verification, "vocab_check": {"ok": vocab_ok, "note": vocab_note},
               "onnxruntime": ort.__version__, "numpy": np.__version__, "python": sys.version.split()[0],
               "opencv": cv2.__version__, "vocab": ocr_vocab_summary(),
               "model_io": {n: describe_model(a.weights / n) for n in
                            (["det.onnx", "rec.onnx"] + ([] if a.skip_int8 else ["det.int8.onnx", "rec.int8.onnx"]))},
               "pages": [{k: v for k, v in p.items() if k != "path"} for p in pages]}

    variants = [{"name": "fp32", "det": "det.onnx", "rec": "rec.onnx"}]
    if not a.skip_int8:
        variants.append({"name": "int8", "det": "det.int8.onnx", "rec": "rec.int8.onnx"})
    results["runs"] = []
    for v in variants:
        print("run %s (%s + %s)" % (v["name"], v["det"], v["rec"]))
        results["runs"].append(run_variant(pages, v, a.weights, max(1, a.reps)))

    if not a.skip_int8:
        results["int8_delta"] = int8_delta(pages, a.weights)
        fp_pages = {p["page"]: p for p in results["runs"][0]["pages"]}
        q_pages = {p["page"]: p for p in results["runs"][1]["pages"]}
        results["int8_vs_fp32_text"] = {
            name: {"same_text": fp_pages[name]["text"] == q_pages[name]["text"],
                   "cer_raw_fp32": fp_pages[name]["cer_raw"], "cer_raw_int8": q_pages[name]["cer_raw"]}
            for name in fp_pages
        }

    if a.compare_reference or a.all:
        print("reference package comparison")
        results["reference_check"] = compare_reference(pages, a.weights)

    if a.fixtures or a.all:
        results["fixtures"] = make_fixtures(pages, a.weights)

    (a.out / "results.json").write_text(json.dumps(results, ensure_ascii=False, indent=1), encoding="utf-8")
    if "reference_check" in results:
        (a.out / "reference_check.json").write_text(json.dumps(results["reference_check"], ensure_ascii=False, indent=1), encoding="utf-8")
    print("wrote %s" % (a.out / "results.json"))

    # compact CER table for the report
    print("\nCER summary (raw / marks-removed):")
    for run in results["runs"]:
        for pg in run["pages"]:
            print("  %-5s %-24s raw %5.2f%%  bare %5.2f%%  %5.3f s/page" % (
                run["variant"], pg["page"], pg["cer_raw"] * 100, pg["cer_bare"] * 100, pg["timing_s"]["page_median"]))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
