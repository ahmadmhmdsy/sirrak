#!/usr/bin/env python3
"""Map arabic-char-chat-28m safetensors tensors onto the Kotlin/GGUF runtime.

Usage (from the repository root, after inspect.py has downloaded files):
  python tools/safetensors/compare_hourglass.py build/tmp/safetensors/arabic-char-chat-28m

Requires: numpy, safetensors, and the downloaded model.safetensors plus the
three GGUF files and verify.json (see docs/83-safetensors-host-experiment.md).
"""

from __future__ import annotations

import importlib.util
import json
import os
import re
import sys
from pathlib import Path

# This directory contains inspect.py, which would shadow the stdlib module of
# the same name. Remove it before importing numpy/dataclasses.
_HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:] = [p for p in sys.path if os.path.abspath(p or os.getcwd()) != _HERE]

import numpy as np
from safetensors.numpy import load_file

_spec = importlib.util.spec_from_file_location("safetensors_inspect", Path(_HERE) / "inspect.py")
inspect = importlib.util.module_from_spec(_spec)
assert _spec.loader is not None
sys.modules[_spec.name] = inspect
_spec.loader.exec_module(inspect)

STAGES = ("pre", "mid", "post")
BLOCK_FIELDS = {
    "attn.gate.weight": "attn_gate.weight",
    "attn.o.weight": "attn_output.weight",
    "attn.qkv.weight": "attn_qkv.weight",
    "attn.qn.w": "attn_q_norm.weight",
    "attn.kn.w": "attn_k_norm.weight",
    "n1.w": "attn_norm.weight",
    "n2.w": "ffn_norm.weight",
    "w1.weight": "ffn_gate.weight",
    "w2.weight": "ffn_down.weight",
    "w3.weight": "ffn_up.weight",
}
TOP = {
    "emb.weight": "token_embd.weight",
    "head.weight": "output.weight",
    "pool.weight": "hg_pool.weight",
    "up.weight": "hg_up.weight",
    "norm.w": "output_norm.weight",
    "null": "hg_null_chunk",
}
BLOCK_RE = re.compile(r"^(pre|mid|post)\.(\d+)\.(.+)$")


def map_name(name: str) -> str | None:
    if name in TOP:
        return TOP[name]
    m = BLOCK_RE.match(name)
    if not m:
        return None
    stage, index, rest = m.groups()
    return f"{stage}.{index}.{BLOCK_FIELDS.get(rest, '?')}"


def raw_tensor(path: Path, t: object, data_base: int) -> np.ndarray:
    nbytes = t.nbytes
    if nbytes is None:
        raise ValueError(f"cannot size {t.name}")
    with path.open("rb") as f:
        f.seek(data_base + t.offset)
        raw = f.read(nbytes)
    if len(raw) != nbytes:
        raise ValueError(f"{t.name}: short read")
    return np.frombuffer(raw, dtype=np.uint8)


def dequant_q8_0(raw: np.ndarray, numel: int) -> np.ndarray:
    blocks = raw.reshape(-1, 34)
    if blocks.shape[0] * 32 != numel:
        raise ValueError("q8_0 block count mismatch")
    d = blocks[:, :2].copy().view(np.float16).astype(np.float32)[:, 0]
    q = blocks[:, 2:].copy().view(np.int8).astype(np.float32)
    return (q * d[:, None]).reshape(-1)


def values_for(path: Path, t: object, data_base: int) -> np.ndarray:
    raw = raw_tensor(path, t, data_base)
    numel = 1
    for d in t.dims:
        numel *= d
    if t.type_name == "F32":
        return np.frombuffer(raw.tobytes(), dtype="<f4").astype(np.float32)
    if t.type_name == "F16":
        return np.frombuffer(raw.tobytes(), dtype="<f2").astype(np.float32)
    if t.type_name == "Q8_0":
        return dequant_q8_0(raw, numel)
    raise ValueError(f"unsupported GGUF type {t.type_name} for {t.name}")


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: compare_hourglass.py <downloaded-char-chat-dir>", file=sys.stderr)
        return 2
    root = Path(sys.argv[1])
    st = inspect.read_safetensors(root / "model.safetensors")
    f16 = inspect.read_gguf(root / "arabic-char-chat-28m-f16.gguf")
    q8 = inspect.read_gguf(root / "arabic-char-chat-28m-q8_0.gguf")
    guard = inspect.read_gguf(root / "arabic-char-chat-28m-q8_0-guard.gguf")
    sf = load_file(str(root / "model.safetensors"))
    verify = json.loads((root / "verify.json").read_text(encoding="utf-8"))

    print(f"safetensors: {len(st.tensors)} tensors, {st.file_size} bytes")
    print(f"f16 GGUF:    {len(f16.tensors)} tensors, {f16.file_size} bytes")
    print(f"q8_0 GGUF:   {len(q8.tensors)} tensors, {q8.file_size} bytes")
    print(f"guard GGUF:  {len(guard.tensors)} tensors, {guard.file_size} bytes")
    print(f"verify: params={verify['params']} f16={verify['gguf']['f16']} q8_0={verify['gguf']['q8_0']}")
    print()

    st_by_gguf: dict[str, str] = {}
    for name in sf:
        mapped = map_name(name)
        if mapped is None:
            print(f"UNMAPPED safetensors tensor: {name}")
            continue
        st_by_gguf[mapped] = name
    print(f"mapped {len(st_by_gguf)}/{len(sf)} safetensors tensors")
    print(f"GGUF names missing from safetensors: {sorted(set(t.name for t in f16.tensors) - set(st_by_gguf))}")
    print(f"safetensors names missing from GGUF: {sorted(set(st_by_gguf) - set(t.name for t in f16.tensors))}")
    print()

    def compare(label: str, g: object, exact_f16: bool, max_rows: int = 0) -> None:
        by_name = {t.name: t for t in g.tensors}
        rows = []
        bad = []
        for gguf_name, sf_name in st_by_gguf.items():
            gt = by_name.get(gguf_name)
            if gt is None:
                bad.append((gguf_name, "missing in GGUF"))
                continue
            arr = np.asarray(sf[sf_name], dtype=np.float32).reshape(-1)
            got = values_for(root / g.path.name, gt, g.data_base)
            if got.size != arr.size:
                bad.append((gguf_name, f"size {got.size} vs {arr.size}"))
                continue
            if exact_f16 and gt.type_name == "F16":
                ok = np.array_equal(
                    np.asarray(sf[sf_name], dtype=np.float16).reshape(-1).view(np.uint16),
                    got.astype(np.float16).reshape(-1).view(np.uint16),
                )
                diff = np.abs(arr - got)
                rows.append((gguf_name, gt.type_name, gt.dims, diff.max(), diff.mean(), ok))
            else:
                diff = np.abs(arr - got)
                rows.append((gguf_name, gt.type_name, gt.dims, diff.max(), diff.mean(), None))
        exact = sum(1 for r in rows if r[5] is True)
        max_abs = max((r[3] for r in rows), default=0.0)
        mean_abs = sum((r[4] for r in rows), 0.0) / max(1, len(rows))
        print(f"{label}: {len(rows)} compared, {exact} exact-f16, max_abs={max_abs:.6g}, mean_abs={mean_abs:.6g}")
        if bad:
            print("  BAD:", bad)
        for r in rows[:max_rows]:
            print(f"  {r[0]}|{r[1]}|{r[2]}|max_abs={r[3]:.6g}|mean_abs={r[4]:.6g}|exact={r[5]}")

    compare("f16 GGUF vs safetensors", f16, exact_f16=True, max_rows=12)
    compare("q8_0 GGUF vs safetensors", q8, exact_f16=False, max_rows=12)
    compare("q8_0-guard model part vs safetensors", guard, exact_f16=False, max_rows=0)

    print()
    print("guard-only tensors in q8_0-guard (not in model.safetensors):")
    for t in guard.tensors:
        if t.name not in st_by_gguf:
            print(f"  {t.name}|{t.type_name}|{t.dims}|{t.nbytes} B")
    print()
    print("name mapping examples (safetensors -> GGUF runtime):")
    for sf_name in [
        "emb.weight",
        "head.weight",
        "pre.0.attn.qkv.weight",
        "pre.0.attn.qn.w",
        "pre.0.n1.w",
        "pre.0.w1.weight",
        "pre.0.w2.weight",
        "pool.weight",
        "null",
        "norm.w",
    ]:
        print(f"  {sf_name} -> {map_name(sf_name)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
