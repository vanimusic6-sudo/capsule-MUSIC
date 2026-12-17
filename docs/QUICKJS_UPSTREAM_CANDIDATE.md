# Upstream candidate — native qualification only

Base: ff2f156261782ff14998782728b31d45f62372f7.
Frozen device-tested experiment and its hashes remain unchanged on
experimental/dev-unstable-20261208. No merge or deployment is authorized.

## Fixed candidate

- Engine: 6daaa0f12ac4614ffe81376f6f86cc962d4693e7 (observed upstream master).
- Baseline engine: 04be246001599f5995fa2f2d8c91a0f198d3f34c.
- Pinned wrapper and c-vector remain unchanged. The wrapper gitlink is still
  checked against its original reviewed engine; the qualification-only
  override is explicit and fixed.
- Upstream compare reported 174 descendant commits, including core memory,
  compiler, allocation and interrupt fixes. Examples:
  cd97c2b4a8 (backtrace use-after-free during OOM),
  e8b69194b3 (compiler variable reference bounds),
  d28175ab5f (iterator stack check),
  a6da4a30d3 (lexical scope bound),
  2519774403 (array allocation overflow checks),
  fa8665bdd4 (array interrupt polling).
  These are upstream commit descriptions, not proof of applicability to
  every prior Capsule input or of absence of other bugs.
- Existing patch_engine.py anchors for the bytecode integer check,
  JS_ReadObject denial, allocator adapter and opcode packing were
  inspected at the selected revision; they still match. Build enforces
  exact anchors again. JNI overlay and fixed ABI checks remain.
- New Intl/Temporal components are excluded by the existing limited
  source list and an additional compile-time guard for the candidate.
  quickjs-libc/CLI are not linked by the wrapper's CMake source list.

## Qualification

The candidate branch has a dedicated read-only CI workflow using the
same native smoke/lifecycle/interrupt tests, compile-only bounded parser
fuzzing, pinned NDK, ELF hardening and JNI symbol checks. The candidate
is marked UNAPPROVED_NATIVE_ONLY in its evidence. The original package
validator still pins the old source revisions and final output hashes.
Candidate mode may compile the unchanged Kotlin wrapper to a separate
review-evidence directory, but cannot create a Maven artifact or APK.
The actual packaging CLI still rejects the candidate source identity
and changed native bytes. No installable APK is produced here.
The TEST automatic push trigger excludes this branch namespace; the DEV
trigger does not select it. Do not manually dispatch APK workflows here.

The compile and sanitizer results are pending. Header spot checks are
not a complete ABI review. Changes in JSValue representation, error
semantics, generated native code, memory use and runtime behavior must
be assessed from real build results. A passing native build is not
Android device validation, independent review or publisher attestation.
Do not relax the frozen hashes or add remote inputs, resolver integration,
account data, host bindings, bytecode loading or network access.

## First successful build and paired reproducibility check

Candidate #2 (run 49993289791, commit 58fe623) completed successfully:
both native policy variants passed 32/32 lifecycle and 16/16
interruption/recovery cycles, bounded 2000-input compile-only fuzzing
passed, and the ARM64 ELF/JNI checks passed (31 expected JNI symbols).
Artifact 17088530510 is native evidence only.

Next CI runs two independent hosted jobs: one native-only and one
native plus a source-built Kotlin wrapper with the same pinned JDK
major, Gradle version and existing compile/compiler dependency pins.
The wrapper's actual classes.jar must equal the frozen 47aba21
baseline SHA-256; the three dependency inventories must match their
existing exact byte pins. Both jobs compute SHA-256 of the actual
native output, and a separate job requires exact equality. No new
output hash is learned or used for production packaging. The first
successful native run did not establish byte-for-byte reproducibility.
These checks do not demonstrate Android JNI runtime compatibility,
publisher authentication or independent security approval. The
previous frozen branch and its source and output checks are unchanged.
