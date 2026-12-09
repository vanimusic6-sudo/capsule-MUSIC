#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Apply the Capsule source-only overlay to the exact reviewed QuickJS revision."""
import sys
from pathlib import Path

path = Path(sys.argv[1])
source = path.read_text(encoding="utf-8")

def replace_once(old: str, new: str) -> None:
    global source
    if source.count(old) != 1:
        raise SystemExit("QuickJS patch anchor mismatch; review the upstream revision")
    source = source.replace(old, new, 1)

# INT_MAX is declared by the standard C limits header, not inttypes.h.
replace_once("#include <inttypes.h>\n", "#include <inttypes.h>\n#include <limits.h>\n")

# Independent implementation of the range check discussed in upstream PR #553.
replace_once(
    "static int bc_get_leb128_int(BCReaderState *s, int *pval)\n"
    "{\n"
    "    return bc_get_leb128(s, (uint32_t *)pval);\n"
    "}",
    "/* Capsule: reject out-of-range positive integer fields before narrowing. */\n"
    "static int bc_get_leb128_int(BCReaderState *s, int *pval)\n"
    "{\n"
    "    uint32_t decoded;\n"
    "    *pval = 0;\n"
    "    if (bc_get_leb128(s, &decoded) < 0)\n"
    "        return -1;\n"
    "    if (decoded > INT_MAX) {\n"
    "        JS_ThrowSyntaxError(s->ctx, \"integer overflow while reading bytecode\");\n"
    "        s->error_state = -1;\n"
    "        return -1;\n"
    "    }\n"
    "    *pval = (int)decoded;\n"
    "    return 0;\n"
    "}",
)
# UBSan found an incompatible indirect call in DynBuf's allocator.
# Match DynBufReallocFunc exactly, rather than casting the function pointer.
replace_once(
    "static inline void js_dbuf_init(JSContext *ctx, DynBuf *s)\n",
    "/* Capsule: type-safe allocator callback for DynBuf and Unicode. */\n"
    "static void *capsule_dbuf_realloc(void *opaque, void *ptr, size_t size)\n"
    "{\n"
    "    return js_realloc_rt((JSRuntime *)opaque, ptr, size);\n"
    "}\n\n"
    "static inline void js_dbuf_init(JSContext *ctx, DynBuf *s)\n",
)
old_allocator = "(DynBufReallocFunc *)js_realloc_rt"
if source.count(old_allocator) != 2:
    raise SystemExit("QuickJS allocator call sites changed; review required")
source = source.replace(old_allocator, "capsule_dbuf_realloc")

# Defense in depth: no binary object reader is reachable in the shipping overlay.
# Source evaluation still uses QuickJS's own internal compiled representation.
replace_once(
    "JSValue JS_ReadObject(JSContext *ctx, const uint8_t *buf, size_t buf_len,\n"
    "                       int flags)\n"
    "{\n",
    "JSValue JS_ReadObject(JSContext *ctx, const uint8_t *buf, size_t buf_len,\n"
    "                       int flags)\n"
    "{\n"
    "#ifdef CAPSULE_SOURCE_ONLY\n"
    "    /* Capsule: reject all serialized object/bytecode inputs, before parsing. */\n"
    "    return JS_ThrowTypeError(ctx, \"binary object loading disabled\");\n"
    "#endif\n",
)
# UBSan: M4's signed high-byte shift overflows for opcodes >= 128.
# Keep the exact int variadic ABI; avoid both signed shift UB and an
# out-of-range unsigned-to-signed conversion on the supported 32-bit int ABI.
replace_once(
    "#define M4(op1, op2, op3, op4)  ((op1) | ((op2) << 8) | ((op3) << 16) | ((op4) << 24))",
    "/* Capsule: pack unsigned bits, then preserve code_match's signed int ABI. */\nstatic inline int capsule_pack_op4(int a, int b, int c, int d)\n{\n    uint32_t bits = (uint32_t)a | ((uint32_t)b << 8) |\n                    ((uint32_t)c << 16) | ((uint32_t)d << 24);\n    return bits <= INT32_MAX ? (int)bits : -1 - (int)(UINT32_MAX - bits);\n}\n#define M4(op1, op2, op3, op4) capsule_pack_op4((op1), (op2), (op3), (op4))",
)

path.write_text(source, encoding="utf-8")
