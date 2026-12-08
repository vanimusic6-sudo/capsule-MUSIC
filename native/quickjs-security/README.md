# Capsule QuickJS source overlay (experimental)

This is a source-level downstream overlay, not a separately hosted GitHub fork.
The upstream QuickJS-KT 1.0.18 source, native QuickJS and c-vector revisions are
pinned by full commit IDs in build.sh and verified against the wrapper's gitlinks.
No upstream Gradle publication scripts, signing secrets or account information
are used. Licenses: Apache-2.0 wrapper, MIT QuickJS and MIT c-vector. License
texts and the modified source diff are included in the candidate artifact.

The patch independently implements the positive integer narrowing check
described in https://github.com/bellard/quickjs/pull/553 and also rejects all
serialized object reads at the native entrypoint when CAPSULE_SOURCE_ONLY is
defined. The upstream proposal is not assumed to be merged or comprehensive.
The diagnostic runtime must continue to use source-only fixtures and no host
bindings or network. Neither an unreviewed bytecode input nor an external script
is executed by this pipeline.

The workflow performs two ASan/UBSan smoke tests (benign local roundtrip and
source-only rejection), then builds a separate Android ARM64 JNI candidate.
It records source identities, license files, patch, ELF inventory and SHA-256
checksums. These checksums describe a particular build, not an independently
trusted signature or a proven reproducible build. The compiler/runner image
is not completely pinned. The candidate is not automatically inserted into APKs.

Remaining gates: actual successful CI results, independent review of native
security fixes, expanded sanitizer regression/fuzz coverage, exact ABI/JNI
compatibility including on-device tests, reviewed artifact pinning, and
independent watchdog/IPC tests. The existing application still uses its
quarantined Maven binary in DEV/TEST until a validated replacement is explicitly
wired into the build. Production and transport are unchanged.
