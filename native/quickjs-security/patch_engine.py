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
path.write_text(source, encoding="utf-8")
