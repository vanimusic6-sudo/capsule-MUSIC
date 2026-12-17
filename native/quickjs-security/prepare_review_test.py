#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Separate diagnostic TEST packaging. Never used by the baseline APK workflows."""
import re
import sys
import zipfile
from pathlib import Path
import package_candidate as p

# Observed independently in native-review and wrapper-review of run 50007308548.
ENGINE = "6daaa0f12ac4614ffe81376f6f86cc962d4693e7"
LIB_SHA256 = "67f7d9b7e364d80093bcbb1d009e5dd9822e909bf9faeeac905499634fa178ad"
REVISIONS = p.EXPECTED_SOURCE_REVISIONS.replace(
    b"04be246001599f5995fa2f2d8c91a0f198d3f34c", ENGINE.encode("ascii"))
NATIVE_MARKER = (
    "UNAPPROVED_NATIVE_ONLY\nCONFIG_TEMPORAL_INTL=disabled\n"
    "wrapper-gitlink=04be246001599f5995fa2f2d8c91a0f198d3f34c\n"
    "candidate-engine=" + ENGINE + "\n"
).encode("ascii")
WRAPPER_MARKER = b"UNAPPROVED_WRAPPER_EVIDENCE_ONLY\n"
WRAPPER_FILES = {
    "classes.jar", "proguard.txt", "source-revisions.txt",
    "compile-classpath.txt", "compile-classpath-all.txt",
    "compiler-classpath.txt", "REVIEW_ONLY.txt",
}


def read_evidence(directory, expected):
    root = Path(directory)
    p.require(root.is_dir() and not root.is_symlink(), "Invalid review evidence directory")
    records = p.bounded_file(root / "SHA256SUMS", 16384).decode("ascii").splitlines()
    digests = {}
    for record in records:
        match = re.fullmatch(r"([0-9a-f]{64})  ([a-zA-Z0-9_.-]+)", record)
        p.require(match is not None, "Malformed review evidence")
        digest, name = match.groups()
        p.require(name in expected and name not in digests, "Unexpected review evidence")
        digests[name] = digest
    p.require(digests.keys() == expected, "Incomplete review evidence")
    data = {name: p.bounded_file(root / name, p.LIMIT) for name in sorted(expected)}
    p.require(all(p.sha(data[name]) == digests[name] for name in expected),
              "Review evidence checksum mismatch")
    p.require(data["source-revisions.txt"] == REVISIONS, "Wrong candidate source revisions")
    return data


def native(directory):
    data = read_evidence(directory, p.CANDIDATE_FILES | {"REVIEW_ONLY.txt"})
    p.require(data["REVIEW_ONLY.txt"] == NATIVE_MARKER, "Wrong native review marker")
    lib = data["libquickjs.so"]
    p.require(p.sha(lib) == LIB_SHA256, "Native candidate differs from paired CI observation")
    p.verify_elf(lib)
    p.verify_jni_symbols(data["jni-symbols.txt"].decode("ascii").splitlines())
    return lib


def prepare(directory, wrapper, destination):
    lib = native(directory)
    data = read_evidence(wrapper, WRAPPER_FILES)
    p.require(data["REVIEW_ONLY.txt"] == WRAPPER_MARKER, "Wrong wrapper review marker")
    p.require(p.sha(data["classes.jar"]) == p.REVIEWED_OUTPUT_SHA256["classes.jar"],
              "Wrapper differs from device-tested baseline")
    p.require(data["compile-classpath.txt"] == p.EXPECTED_WRAPPER_COMPILE_CLASSPATH,
              "Wrong wrapper compile pins")
    p.verify_compile_inventory(data["compile-classpath-all.txt"])
    p.verify_compiler_inventory(data["compiler-classpath.txt"])
    aar = p.source_aar(data["classes.jar"], data["proguard.txt"], lib)
    # Existing Gradle exclusive local repository, on this branch's TEST runner
    # only. No publication, release signer or relaxed baseline pins.
    out = Path(destination) / p.GROUP.replace(".", "/") / p.MODULE / p.LOCAL
    out.mkdir(parents=True, exist_ok=False)
    stem = p.MODULE + "-" + p.LOCAL
    (out / (stem + ".pom")).write_bytes(p.local_pom())
    (out / (stem + ".aar")).write_bytes(aar)
    print("Diagnostic candidate AAR SHA-256:", p.sha(aar))
    print("Diagnostic candidate native SHA-256:", p.sha(lib))


def verify(directory, apk):
    lib = native(directory)
    with zipfile.ZipFile(apk) as archive:
        libs = [entry for entry in archive.infolist()
                if entry.filename.rsplit("/", 1)[-1].lower() == "libquickjs.so"]
        p.require(len(libs) == 1 and libs[0].filename == p.APK_JNI
                  and libs[0].file_size == len(lib),
                  "TEST APK must contain exactly one candidate ARM64 library")
        p.require(archive.read(libs[0]) == lib, "TEST APK contains wrong native bytes")
    print("TEST APK candidate native SHA-256:", p.sha(lib))


if __name__ == "__main__":
    if len(sys.argv) == 5 and sys.argv[1] == "prepare":
        prepare(*sys.argv[2:])
    elif len(sys.argv) == 4 and sys.argv[1] == "verify":
        verify(*sys.argv[2:])
    else:
        raise SystemExit("Usage: prepare_review_test.py prepare NATIVE WRAPPER DEST | verify NATIVE APK")
