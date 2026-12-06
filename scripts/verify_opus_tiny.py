#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""CPU-only smoke test of the official Helsinki-NLP EN-RU Tiny mobile model.
No application credentials, real lyrics or private user inputs are needed.
"""
import hashlib
import json
import pathlib
import re
import sys
import time

import numpy as np
import sentencepiece as spm
from ai_edge_litert.interpreter import Interpreter

root = pathlib.Path(sys.argv[1])
for name, digest in {
    "model.tflite": "8764c3a42aedbcde2d494a55777d5f2d40955d608e1f4de387df0c3a137adc17",
    "source.spm": "8282335e85cc36ac5ec1cba7ce18399ce948bf72f3c755b1aced54a13b373c02",
}.items():
    if hashlib.sha256((root / name).read_bytes()).hexdigest() != digest:
        raise ValueError("Unexpected model artifact: " + name)
vocab = json.loads((root / "vocab.json").read_text(encoding="utf-8"))
assert len(vocab) == 32001 and set(vocab.values()) == set(range(32001))
assert vocab["</s>"] == 0 and vocab["<pad>"] == 32000
inverse = {i: piece for piece, i in vocab.items()}
sp = spm.SentencePieceProcessor(model_file=str(root / "source.spm"))
runtime = Interpreter(model_path=str(root / "model.tflite"), num_threads=1)
signatures = runtime.get_signature_list()
assert set(signatures) >= {"encode", "prefill", "decode"}, signatures

def details(name):
    runner = runtime.get_signature_runner(name)
    result = runner.get_input_details()
    del runner  # no live runner while invoking a different signature
    return result

def invoke(name, inputs):
    runner = runtime.get_signature_runner(name)
    spec = runner.get_input_details()
    assert set(inputs) == set(spec), (name, set(inputs), set(spec))
    shaped = {}
    for key, value in inputs.items():
        arr = np.asarray(value, dtype=spec[key]["dtype"])
        shape = tuple(spec[key]["shape"])
        if arr.size != int(np.prod(shape)):
            raise ValueError((name, key, arr.shape, shape))
        shaped[key] = np.ascontiguousarray(arr.reshape(shape))
    result = {key: np.array(value, copy=True)
              for key, value in runner(**shaped).items()}
    del runner
    return result

encode_spec = details("encode")
length = int(np.prod(encode_spec["input_ids"]["shape"]))
assert length == 256
prefill_spec = details("prefill")
cache_keys = [key for key in prefill_spec if "kv_cache" in key]
assert 0 < len(cache_keys) <= 16
assert sum(int(np.prod(prefill_spec[k]["shape"])) * np.dtype(prefill_spec[k]["dtype"]).itemsize
           for k in cache_keys) <= 32 * 1024 * 1024

def translate(text):
    ids = [vocab.get(piece, vocab["<unk>"]) for piece in sp.encode(text, out_type=str)] + [0]
    assert len(ids) < length
    mask = np.full(length, -1e9, dtype=np.float32)
    mask[:len(ids)] = 0
    padded = ids + [32000] * (length - len(ids))
    encoder = invoke("encode", {"input_ids": padded,
                                "input_pos": np.arange(length),
                                "pad_mask": mask})["output_0"]
    caches = {k: np.zeros(prefill_spec[k]["shape"], dtype=prefill_spec[k]["dtype"])
              for k in cache_keys}
    last = 32000
    tokens = []
    for step in range(min(100, max(24, len(ids) * 3 + 12))):
        out = invoke("prefill" if step == 0 else "decode",
                     {"decoder_input_ids": [last], "decoder_input_pos": [step],
                      "encoder_hidden_states": encoder, "pad_mask": mask, **caches})
        logits = out["logits"].reshape(-1)
        assert logits.size == len(vocab) and np.all(np.isfinite(logits))
        logits[32000] = -np.inf
        logits[vocab["<unk>"]] = -np.inf
        last = int(np.argmax(logits))
        if last == 0:
            return sp.decode([inverse[i] for i in tokens])
        tokens.append(last)
        caches = {k: out[k] for k in cache_keys}
    raise RuntimeError("No EOS within decoding budget")

cases = [
    "Hello, how are you?",
    "I never wanted to hurt you.",
    "I am not afraid of the dark.",
    "You let me down when I needed you most.",
    "I keep my head up even when the world falls apart.",
    "I miss the person I used to be.",
]
rows = []
for case in cases:
    start = time.perf_counter()
    result = translate(case)
    elapsed = round((time.perf_counter() - start) * 1000)
    assert re.search(r"[А-Яа-яЁё]", result), (case, result)
    rows.append({"source": case, "translation": result, "milliseconds": elapsed})
    print(case, "=>", result, f"({elapsed} ms)", flush=True)
report = {"model_bytes": sum(p.stat().st_size for p in root.iterdir() if p.is_file()),
          "threads": 1, "results": rows, "scope": "Linux CPU only; not Android thermal or semantic validation"}
pathlib.Path("opus-tiny-report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2))
