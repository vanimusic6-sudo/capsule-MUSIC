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
is not completely pinned. The temporary native source/build path is normalized
with Clang's file-prefix map to reduce build-path-dependent differences;
cross-run equality must still be demonstrated by CI.

DEV and TEST prepare the local source-only Android AAR with the pinned original
wrapper and freshly rebuilt ARM64 JNI library. The diagnostic classpath check
compares the resolved AAR to the local prepared archive, while the final APK
check requires exact candidate JNI bytes. These checks do not authenticate the
publisher or a compromised build environment.

See docs/QUICKJS_SECURITY_GATE.md for current evidence and remaining gates.
Production and transport are unchanged. External input is still disabled.
