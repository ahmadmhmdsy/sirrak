#!/usr/bin/env python3
"""Inspect safetensors and GGUF headers without loading tensor data.

This is the host-side evidence tool for docs/83-safetensors-host-experiment.md.
It uses only the Python standard library. It validates that every safetensors
data range lies inside the file, that ranges do not overlap, and that supported
dtypes have the byte length their shape implies.

Usage (from the repository root):
  python tools/safetensors/inspect.py build/tmp/safetensors/arabic-char-chat-28m/model.safetensors
  python tools/safetensors/inspect.py build/tmp/safetensors --json build/tmp/safetensors/inventory.json
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import struct
import sys

# This file is named inspect.py on purpose (the task calls for that name), which
# would shadow the stdlib inspect module used by dataclasses. Drop our own
# directory from sys.path before importing the standard library.
_HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:] = [p for p in sys.path if os.path.abspath(p or os.getcwd()) != _HERE]

from dataclasses import dataclass
from pathlib import Path
from typing import Any, Iterable

# safetensors dtypes. NONE means the dtype is packed / not byte-aligned, so the
# reader trusts the explicit data_offsets length instead of recomputing it.
SAFETENSORS_DTYPE_SIZES: dict[str, int | None] = {
    "BOOL": 1,
    "U8": 1,
    "I8": 1,
    "F8_E4M3": 1,
    "F8_E5M2": 1,
    "F8_E8M0": 1,
    "I16": 2,
    "U16": 2,
    "F16": 2,
    "BF16": 2,
    "I32": 4,
    "U32": 4,
    "F32": 4,
    "I64": 8,
    "U64": 8,
    "F64": 8,
    "F4": None,
    "F6_E2M3": None,
    "F6_E3M2": None,
}

# GGML tensor type ids (llama.cpp / GGUF). Only the types present in the
# char-chat files are sized; the table still names every common type.
GGML_TYPES: dict[int, tuple[str, int | None, int | None]] = {
    0: ("F32", 1, 4),
    1: ("F16", 1, 2),
    2: ("Q4_0", 32, 18),
    3: ("Q4_1", 32, 20),
    6: ("Q5_0", 32, 22),
    7: ("Q5_1", 32, 24),
    8: ("Q8_0", 32, 34),
    9: ("Q8_1", 32, 36),
    10: ("Q2_K", 256, 84),
    11: ("Q3_K", 256, 110),
    12: ("Q4_K", 256, 144),
    13: ("Q5_K", 256, 176),
    14: ("Q6_K", 256, 210),
    15: ("Q8_K", 256, 292),
    16: ("IQ2_XXS", 256, 66),
    17: ("IQ2_XS", 256, 74),
    18: ("IQ3_XXS", 256, 98),
    19: ("IQ1_S", 256, 50),
    20: ("IQ4_NL", 32, 18),
    21: ("IQ3_S", 256, 110),
    22: ("IQ2_S", 256, 82),
    23: ("IQ4_XS", 256, 136),
    24: ("I8", 1, 1),
    25: ("I16", 1, 2),
    26: ("I32", 1, 4),
    27: ("I64", 1, 8),
    28: ("F64", 1, 8),
    29: ("IQ1_M", 256, 56),
    30: ("BF16", 1, 2),
    31: ("Q4_0_4_4", 32, 18),
    32: ("Q4_0_4_8", 32, 18),
    33: ("Q4_0_8_8", 32, 18),
    34: ("TQ1_0", 256, 54),
    35: ("TQ2_0", 256, 66),
}


class FormatError(ValueError):
    """A malformed or unsupported input file."""


@dataclass
class Tensor:
    name: str
    dtype: str
    shape: list[int]
    begin: int
    end: int
    absolute_begin: int
    absolute_end: int

    @property
    def numel(self) -> int:
        n = 1
        for d in self.shape:
            n *= d
        return n

    @property
    def nbytes(self) -> int:
        return self.end - self.begin


@dataclass
class SafetensorsInventory:
    path: Path
    file_size: int
    header_length: int
    metadata: dict[str, str]
    tensors: list[Tensor]
    sha256: str | None = None


@dataclass
class GgufTensor:
    name: str
    dims: list[int]
    type_id: int
    type_name: str
    offset: int
    nbytes: int | None


@dataclass
class GgufInventory:
    path: Path
    file_size: int
    version: int
    metadata: dict[str, Any]
    tensors: list[GgufTensor]
    data_base: int
    sha256: str | None = None


def read_exact(fh: Any, n: int) -> bytes:
    b = fh.read(n)
    if len(b) != n:
        raise FormatError(f"unexpected EOF: wanted {n} bytes, got {len(b)}")
    return b


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def read_safetensors(path: Path, do_sha256: bool = False) -> SafetensorsInventory:
    file_size = path.stat().st_size
    if file_size < 8:
        raise FormatError(f"{path}: file is shorter than the 8-byte header length")
    with path.open("rb") as f:
        (header_length,) = struct.unpack("<Q", read_exact(f, 8))
        if header_length > file_size - 8:
            raise FormatError(
                f"{path}: header length {header_length} exceeds file length {file_size}"
            )
        if header_length > 100 * 1024 * 1024:
            raise FormatError(f"{path}: implausible header length {header_length}")
        raw = read_exact(f, header_length)
        try:
            header = json.loads(raw.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError) as e:
            raise FormatError(f"{path}: header is not UTF-8 JSON: {e}") from e
        if not isinstance(header, dict):
            raise FormatError(f"{path}: header root must be a JSON object")
        metadata = header.pop("__metadata__", {})
        if metadata is None:
            metadata = {}
        if not isinstance(metadata, dict) or any(
            not isinstance(k, str) or not isinstance(v, str) for k, v in metadata.items()
        ):
            raise FormatError(f"{path}: __metadata__ must be an object of strings")
        data_base = 8 + header_length
        tensors: list[Tensor] = []
        for name, entry in header.items():
            if not isinstance(name, str) or not name:
                raise FormatError(f"{path}: tensor name must be a non-empty string")
            if not isinstance(entry, dict):
                raise FormatError(f"{path}: tensor {name!r} must be an object")
            dtype = entry.get("dtype")
            shape = entry.get("shape")
            offsets = entry.get("data_offsets")
            if not isinstance(dtype, str) or dtype not in SAFETENSORS_DTYPE_SIZES:
                raise FormatError(f"{path}: tensor {name!r} has unknown dtype {dtype!r}")
            if not isinstance(shape, list) or any(
                not isinstance(d, int) or isinstance(d, bool) or d < 0 for d in shape
            ):
                raise FormatError(f"{path}: tensor {name!r} has invalid shape {shape!r}")
            if not isinstance(offsets, list) or len(offsets) != 2 or any(
                not isinstance(x, int) or isinstance(x, bool) for x in offsets
            ):
                raise FormatError(f"{path}: tensor {name!r} has invalid data_offsets {offsets!r}")
            begin, end = offsets
            if begin < 0 or end < begin:
                raise FormatError(f"{path}: tensor {name!r} has reversed data_offsets {offsets!r}")
            absolute_begin = data_base + begin
            absolute_end = data_base + end
            if absolute_end > file_size:
                raise FormatError(
                    f"{path}: tensor {name!r} ends at {absolute_end}, file is {file_size}"
                )
            numel = 1
            for d in shape:
                numel *= d
            elem = SAFETENSORS_DTYPE_SIZES[dtype]
            if elem is not None and (end - begin) != numel * elem:
                raise FormatError(
                    f"{path}: tensor {name!r} has {end - begin} bytes, shape/dtype need {numel * elem}"
                )
            tensors.append(
                Tensor(
                    name=name,
                    dtype=dtype,
                    shape=shape,
                    begin=begin,
                    end=end,
                    absolute_begin=absolute_begin,
                    absolute_end=absolute_end,
                )
            )
        ranges = sorted((t.begin, t.end, t.name) for t in tensors)
        for prev, cur in zip(ranges, ranges[1:]):
            if cur[0] < prev[1]:
                raise FormatError(
                    f"{path}: tensors {prev[2]!r} and {cur[2]!r} have overlapping data ranges"
                )
        return SafetensorsInventory(
            path=path,
            file_size=file_size,
            header_length=header_length,
            metadata={str(k): str(v) for k, v in metadata.items()},
            tensors=tensors,
            sha256=sha256_file(path) if do_sha256 else None,
        )


def _gguf_string(f: Any) -> str:
    (n,) = struct.unpack("<Q", read_exact(f, 8))
    if n > 64 * 1024 * 1024:
        raise FormatError(f"implausible GGUF string length {n}")
    b = read_exact(f, n)
    return b.decode("utf-8", errors="replace")


def _gguf_value(f: Any, value_type: int) -> Any:
    if value_type == 0:
        return read_exact(f, 1)[0]
    if value_type == 1:
        return struct.unpack("<b", read_exact(f, 1))[0]
    if value_type == 2:
        return struct.unpack("<H", read_exact(f, 2))[0]
    if value_type == 3:
        return struct.unpack("<h", read_exact(f, 2))[0]
    if value_type == 4:
        return struct.unpack("<I", read_exact(f, 4))[0]
    if value_type == 5:
        return struct.unpack("<i", read_exact(f, 4))[0]
    if value_type == 6:
        return struct.unpack("<f", read_exact(f, 4))[0]
    if value_type == 7:
        return bool(read_exact(f, 1)[0])
    if value_type == 8:
        return _gguf_string(f)
    if value_type == 9:
        elem_type = struct.unpack("<I", read_exact(f, 4))[0]
        (n,) = struct.unpack("<Q", read_exact(f, 8))
        if n > 16 * 1024 * 1024:
            raise FormatError(f"implausible GGUF array length {n}")
        return [_gguf_value(f, elem_type) for _ in range(n)]
    if value_type in (10, 11):
        return struct.unpack("<Q", read_exact(f, 8))[0]
    if value_type == 12:
        return struct.unpack("<d", read_exact(f, 8))[0]
    raise FormatError(f"unsupported GGUF metadata value type {value_type}")


def _gguf_nbytes(type_id: int, numel: int) -> int | None:
    if type_id not in GGML_TYPES:
        return None
    _, block, type_size = GGML_TYPES[type_id]
    if block is None or type_size is None:
        return None
    if numel % block != 0:
        raise FormatError(f"tensor has {numel} elements, not a multiple of block size {block}")
    return (numel // block) * type_size


def read_gguf(path: Path, do_sha256: bool = False) -> GgufInventory:
    file_size = path.stat().st_size
    with path.open("rb") as f:
        magic = read_exact(f, 4)
        if magic != b"GGUF":
            raise FormatError(f"{path}: not a GGUF file")
        version = struct.unpack("<I", read_exact(f, 4))[0]
        if version != 3:
            raise FormatError(f"{path}: unsupported GGUF version {version}")
        tensor_count = struct.unpack("<Q", read_exact(f, 8))[0]
        kv_count = struct.unpack("<Q", read_exact(f, 8))[0]
        metadata: dict[str, Any] = {}
        for _ in range(kv_count):
            key = _gguf_string(f)
            value_type = struct.unpack("<I", read_exact(f, 4))[0]
            metadata[key] = _gguf_value(f, value_type)
        infos: list[tuple[str, list[int], int, int]] = []
        for _ in range(tensor_count):
            name = _gguf_string(f)
            n_dims = struct.unpack("<I", read_exact(f, 4))[0]
            if n_dims > 8:
                raise FormatError(f"{path}: tensor {name!r} has {n_dims} dimensions")
            dims = [struct.unpack("<Q", read_exact(f, 8))[0] for _ in range(n_dims)]
            type_id = struct.unpack("<I", read_exact(f, 4))[0]
            offset = struct.unpack("<Q", read_exact(f, 8))[0]
            infos.append((name, dims, type_id, offset))
        alignment = int(metadata.get("general.alignment", 32))
        if alignment <= 0:
            raise FormatError(f"{path}: invalid general.alignment {alignment}")
        pos = f.tell()
        data_base = pos + ((alignment - pos % alignment) % alignment)
        tensors: list[GgufTensor] = []
        for name, dims, type_id, offset in infos:
            numel = 1
            for d in dims:
                numel *= d
            nbytes = _gguf_nbytes(type_id, numel)
            type_name = GGML_TYPES.get(type_id, (f"UNKNOWN({type_id})", None, None))[0]
            absolute = data_base + offset
            if nbytes is not None and absolute + nbytes > file_size:
                raise FormatError(
                    f"{path}: tensor {name!r} ends at {absolute + nbytes}, file is {file_size}"
                )
            tensors.append(GgufTensor(name, dims, type_id, type_name, offset, nbytes))
        return GgufInventory(
            path=path,
            file_size=file_size,
            version=version,
            metadata=metadata,
            tensors=tensors,
            data_base=data_base,
            sha256=sha256_file(path) if do_sha256 else None,
        )


def human(n: int | None) -> str:
    if n is None:
        return "?"
    if n < 1024:
        return f"{n} B"
    if n < 1024 * 1024:
        return f"{n / 1024:.1f} KiB"
    if n < 1024 * 1024 * 1024:
        return f"{n / (1024 * 1024):.2f} MiB"
    return f"{n / (1024 * 1024 * 1024):.2f} GiB"


def print_safetensors(inv: SafetensorsInventory) -> None:
    print(f"FILE {inv.path}")
    print(
        f"  size={inv.file_size} ({human(inv.file_size)}) header={inv.header_length} "
        f"data_base={8 + inv.header_length} tensors={len(inv.tensors)} "
        f"tensor_bytes={sum(t.nbytes for t in inv.tensors)}"
    )
    if inv.sha256:
        print(f"  sha256={inv.sha256}")
    if inv.metadata:
        print("  metadata=" + json.dumps(inv.metadata, ensure_ascii=False, sort_keys=True))
    for t in inv.tensors:
        print(
            f"  {t.name}|{t.dtype}|{t.shape}|{t.nbytes} B|"
            f"offsets={t.begin}:{t.end}|abs={t.absolute_begin}:{t.absolute_end}"
        )
    print()


def print_gguf(inv: GgufInventory) -> None:
    print(f"FILE {inv.path}")
    print(
        f"  GGUF v{inv.version} size={inv.file_size} ({human(inv.file_size)}) "
        f"data_base={inv.data_base} tensors={len(inv.tensors)}"
    )
    if inv.sha256:
        print(f"  sha256={inv.sha256}")
    for k in sorted(inv.metadata):
        if k in {"tokenizer.ggml.tokens", "tokenizer.ggml.merges"}:
            v = inv.metadata[k]
            print(f"  meta {k}=<{len(v)} entries>")
        else:
            v = inv.metadata[k]
            text = json.dumps(v, ensure_ascii=False)
            if len(text) > 200:
                text = text[:197] + "..."
            print(f"  meta {k}={text}")
    for t in inv.tensors:
        print(
            f"  {t.name}|{t.type_name}|{t.dims}|{human(t.nbytes)}|offset={t.offset}"
        )
    print()


def iter_inputs(paths: Iterable[str]) -> Iterable[Path]:
    for raw in paths:
        p = Path(raw)
        if p.is_dir():
            for candidate in sorted(p.rglob("*")):
                if candidate.suffix.lower() in {".safetensors", ".gguf"}:
                    yield candidate
        elif p.suffix.lower() in {".safetensors", ".gguf"}:
            yield p
        else:
            raise FormatError(f"unsupported input {p} (want .safetensors or .gguf)")


def main(argv: list[str] | None = None) -> int:
    for stream in (sys.stdout, sys.stderr):
        reconfigure = getattr(stream, "reconfigure", None)
        if reconfigure is not None:
            reconfigure(encoding="utf-8", errors="replace")
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("paths", nargs="+", help="safetensors/GGUF file or directory")
    ap.add_argument("--json", metavar="PATH", help="write a machine-readable inventory")
    ap.add_argument("--sha256", action="store_true", help="hash each input file")
    args = ap.parse_args(argv)
    records: list[dict[str, Any]] = []
    try:
        for path in iter_inputs(args.paths):
            if path.suffix.lower() == ".safetensors":
                inv = read_safetensors(path, do_sha256=args.sha256)
                print_safetensors(inv)
                records.append(
                    {
                        "kind": "safetensors",
                        "path": str(path),
                        "file_size": inv.file_size,
                        "header_length": inv.header_length,
                        "sha256": inv.sha256,
                        "metadata": inv.metadata,
                        "tensors": [
                            {
                                "name": t.name,
                                "dtype": t.dtype,
                                "shape": t.shape,
                                "bytes": t.nbytes,
                                "data_offsets": [t.begin, t.end],
                            }
                            for t in inv.tensors
                        ],
                    }
                )
            else:
                inv = read_gguf(path, do_sha256=args.sha256)
                print_gguf(inv)
                records.append(
                    {
                        "kind": "gguf",
                        "path": str(path),
                        "file_size": inv.file_size,
                        "version": inv.version,
                        "sha256": inv.sha256,
                        "metadata": {
                            k: (f"<{len(v)} entries>" if isinstance(v, list) else v)
                            for k, v in inv.metadata.items()
                        },
                        "tensors": [
                            {
                                "name": t.name,
                                "dtype": t.type_name,
                                "shape": t.dims,
                                "bytes": t.nbytes,
                                "offset": t.offset,
                            }
                            for t in inv.tensors
                        ],
                    }
                )
    except (OSError, FormatError) as e:
        print(f"ERROR {e}", file=sys.stderr)
        return 1
    if args.json:
        out = Path(args.json)
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(records, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print(f"wrote {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
