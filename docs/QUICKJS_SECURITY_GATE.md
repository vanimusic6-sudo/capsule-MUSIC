# QuickJS experimental security gate

Scope: fixed synthetic source fixtures only, in the non-exported Android isolated
service. No externally supplied script, bytecode, host binding, account token,
network access, resolver integration or arbitrary filesystem path is permitted.

The bundled dependency is quickjs-kt 1.0.18 (Apache-2.0); native QuickJS and c-vector
are MIT. See app/src/main/assets/third_party/quickjs/NOTICE.txt.

Native QuickJS is pinned to 04be246001599f5995fa2f2d8c91a0f198d3f34c.
CVE-2026-88378 affects that revision's bytecode reader:
https://osv.dev/vulnerability/CVE-2026-88378
The upstream report https://github.com/bellard/quickjs/issues/546 also describes
native operations that may exceed interpreter interruption budgets. No bytecode
deserialization is permitted in this probe. These restrictions reduce exposure;
they do not establish that the native library is safe for untrusted inputs.

Release gate: do not enable external script evaluation or resolver integration
until the dependency is reviewed against upstream fixes, artifact provenance is
verified, independent termination is tested on-device, and repeated bounded
fixtures are tested for memory and lifecycle regressions. Retain existing access
controls and transport policy. A successful diagnostic is not authorization
to execute server-supplied scripts.

IPC: app UID only, exact field allowlists, no file descriptors, one valid request
per service instance, and a 32-byte per-request challenge echoed in the reply.
The OS supplies the sender UID. Only fixed numeric diagnostics are returned.
The independent watchdog kills only the isolated worker if its deadline expires.
No app data or secrets are passed to QuickJS. A successful canary check is a
limited test, not proof against every sandbox escape.

## Build quarantine

Only debug and devRelease variants contain the diagnostic implementation and native
QuickJS-KT dependency. The release variant uses a no-op entrypoint and has no
isolated JS service declaration. The existing verifyAndroidJsonRuntime CI task
also rejects QuickJS-KT on the universal production runtime classpath. Both
experimental APK workflows now explicitly select the QuickJS test classes.
This quarantines known-vulnerable code; it does not patch the native CVE or
verify upstream artifact provenance. No external scripts are enabled.

## ARM64 candidate APK integration

DEV and TEST CI rebuild the pinned source-only library before Gradle packaging,
without the signing credentials in the native build environment. A separate local
Maven coordinate contains the original Android wrapper AAR with every original
native library removed and exactly one verified ARM64 replacement. There is no
remote fallback for this coordinate. The signed APK must contain exactly one
QuickJS library, whose SHA-256 matches the freshly built candidate. Gradle is
instructed not to strip it. Other architectures do not have a native QuickJS
implementation in this experimental AAR; the probe remains fail closed.

The original wrapper download is checked against the Maven module metadata hash;
this detects mismatches but is not an independently pinned trust root. Wrapper
class provenance and complete Gradle dependency verification remain open.
JVM tests still substitute upstream JVM 1.0.18 and do not prove the Android patch.
On Android the expected mask is now 255: a new fixed locally compiled benign
bytecode test must fail with the native policy error. No remote scripts enabled.

## Follow-up hardening after ccb741d

DEV and TEST logs recorded the same original wrapper AAR SHA-256. The digest
is now pinned in source and a mismatch fails even if remote metadata also
changes. This is trust on first observation, not proof of upstream authenticity.
Packaging regression tests reject wrong digests, altered native bytes, extra ABIs
and unsafe paths. The native smoke suite also exercises Unicode normalization
and fixed JSON, typed array and regexp fixtures. The worker no longer benchmarks
or runs later JNI tests after a failed runtime gate. The expected device mask
remains 255. All of this is still diagnostic-only; the corrected Android binary
has not yet been tested on the user's physical device. No resolver integration.

## Bounded parser and runtime recovery experiment

The device log for ccb741d reported passed=true, flags=255, canaryStatus=2.
That verifies the previous device diagnostic, not arbitrary script safety.
The new gate adds RECOVERY=256 (expected mask 511): four fresh runtimes must
start without a previous local marker, reject a fixed JS exception, and still
return the expected local value afterwards. No arbitrary input crosses IPC.
A separate libFuzzer harness uses only locally generated mutations of bundled
synthetic seeds; JS_Eval is compile-only, each input gets a fresh limited runtime,
and the CI budget is 2000 runs / 90 seconds with ASan and UBSan. Fuzz results
are included in the native candidate checksum manifest. This is limited parser
coverage, not a comprehensive native audit, Android JNI fuzz test, or proof of
process-death recovery. No external scripts or client playback integration.

## Independent watchdog lifecycle experiment

Device log db70023 confirmed the complete 511 mask. Native CI completed 2000
compile-only fuzz inputs. The next diagnostic sends a fixed watchdog request
from the app UID, with the existing nonce and canary checks. The isolated worker
arms the existing 8 s watchdog, returns a scalar readiness acknowledgement,
and suspends indefinitely without executing JS. The app requires death of the
actual bound Binder in a bounded timing window, unbinds, and only then launches
a normal probe with a new nonce and canary. No disconnect or timeout alone is
accepted as success. Expected log lines: quickjs-watchdog-death passed=true,
quickjs-watchdog-recovery passed=true, and quickjs-isolated-probe flags=511.
This adds a deliberate worker death to each diagnostic-enabled startup. It is a
watchdog scheduling and process lifecycle test, not proof that every possible
native hang can be terminated. No external scripts or playback integration.

## JNI boundary hardening and closed local fixture interface

Device log af655b9 recorded successful watchdog death (8607 ms), fresh-worker
recovery (950 ms), and flags=511. Review of pinned wrapper 673a6df found that
JNI binary evaluation and module graph loading acquire Java byte arrays before
calling the engine's disabled JS_ReadObject. The source-only wrapper overlay
now rejects those two entrypoints and the module loader's bytecode reader
before reading any array. The engine rejection remains in place; compile of
a fixed local benign fixture remains available solely for the existing denial
test. The JNI ABI is unchanged, and the wrapper patch is included in the
candidate checksum manifest. Apache-2.0 and MIT attribution is retained.
The new closed local fixture enum accepts no source, URL, token, or caller data.
Five fixed tests verify scalar integer/boolean/string mapping, template strings,
Unicode and embedded NUL round-trip. Only a Boolean verification result is
returned internally. LOCAL_FIXTURES=512 extends expected mask to 1023.
JNI guard compilation and device tests are pending; this is a targeted review,
not a complete JNI audit. No external script or playback client integration.

## Diagnostic lifecycle cleanup

Device log d065ca9 confirmed watchdog death, recovery and flags=1023. All three
CI workflows succeeded. Routine diagnostic-enabled startup now performs only
the normal probe; the deliberate worker termination test remains an explicit
internal experimental entrypoint, not exposed by a UI or startup trigger.
The service's independent hard deadline remains unchanged. A non-queuing mutex
prevents concurrent diagnostic sessions and is released on every exit including
cancellation. Failure reasons are fixed enums; metrics are emitted only after
full validation. The memory-limit gate now requires the out-of-memory error and
a subsequent correct arithmetic result in the same context. The expected mask
remains 1023. No new dependencies, arbitrary JS input or playback integration.
New CI and physical-device confirmation are still required.

## Local dependency manifest and repeatable packaging

The Android AAR digest remains pinned. Its local POM is now generated from the
reviewed published 1.0.18 dependency manifest (Maven Central), with exact
requested coordinates, scopes and exclusions. No downloaded POM can add
repositories, dependencies or profiles. The replacement JNI ZIP entry has
fixed metadata; tests check repeatability for identical binary and input AAR.
This does not establish byte-for-byte reproducibility of the native build
across toolchains, nor verify transitive dependency hashes or upstream
publisher signatures. Gradle can still select versions through its normal
resolution rules. The existing experimental-only restriction remains in force.

## Current verification record (2026-12-09)

This record supersedes older status statements above; the scope and release
gate remain unchanged.

* Native source pins: wrapper `673a6df92081f53adfb45567d8f38de310ca097a`,
  engine `04be246001599f5995fa2f2d8c91a0f198d3f34c`, c-vector
  `774773d4cb1e66dd736e90e7f482d4f22af464c6`. The GitHub API reports
  valid commit verification for the wrapper and c-vector and an unsigned
  engine commit. The wrapper's v1.0.18 tag resolves to the pinned commit.
  These observations are not independently verified publisher signatures.
* All three bundled license texts were compared byte for byte with their
  pinned upstream counterparts. The native build now requires these
  comparisons to succeed before running upstream build code.
* Both APK workflows at `d29d452` succeeded (DEV 48307417067, TEST
  48307417093), including the selected QuickJsProbeProtocolTest class,
  two 32-cycle native lifecycle checks, and verification of the JNI bytes
  in the APK. The original wrapper AAR digest matched the existing
  SHA-256 pin in both builds. The concurrent-admission regression is a
  JVM test, not concurrent Android Binder instrumentation.
* Android device diagnostics for `d6e94ac` reported two complete 12-cycle
  stress series and five cancellations, followed by successful recovery.
  There was no accumulating PSS increase in those samples. This is not
  continuous-process memory-leak coverage. The current expected mask
  is 1023. Watchdog and stress are explicit manual diagnostics; startup
  runs only the ordinary self-test when diagnostics are enabled.
* The OSV record https://osv.dev/vulnerability/CVE-2026-88378 identifies
  the pinned engine revision. The source-only reader and JNI denial
  restrictions remain mandatory. The Debian tracker
  https://security-tracker.debian.org/tracker/CVE-2026-88378 records a
  different security classification; the local restriction is retained
  regardless. Other published upstream fixes and source-input exposure
  still need revision-specific review; this is not a clean advisory scan.
* Open blockers: independent verification of the published Android AAR's
  authenticity and linkage to its source, transitive dependency provenance,
  review of relevant upstream fixes, and remaining Android lifecycle
  coverage. Do not infer authenticity from matching digests or infer
  arbitrary-source safety from passing synthetic tests.

No external script execution, resolver integration, credentials, network
capability or other access-control changes are authorized by this record.

## Revision-specific advisory review (2026-12-09)

All three workflows at `404b483` succeeded (DEV 48315512705, TEST
48315512691, native 48315512846). Both APK jobs ran 15 packaging tests,
including the exact source revision manifest regression, and verified the
packaged JNI bytes. The native lifecycle checks passed in both policy modes.

The following published fixes are ancestors of the pinned engine
`04be246001599f5995fa2f2d8c91a0f198d3f34c`, as verified using GitHub's
compare API (fix as merge base, zero commits behind):

- CVE-2025-69653: https://nvd.nist.gov/vuln/detail/CVE-2025-69653 ;
  fix `1dbba8a88eaa40d15a8a9b70bb1a0b8fb5b552e6`, pin 57 commits ahead.
- CVE-2025-12745: https://nvd.nist.gov/vuln/detail/CVE-2025-12745 ;
  fix `c6fe5a98fd3ef3b7064e6e0145dfebfe12449fea`, pin 78 commits ahead.

Ancestry confirms inclusion of those commits, not absence of subsequent
regressions. CVE-2026-88378 explicitly names the pinned revision; the existing
source-only and JNI bytecode denial restrictions must remain enabled.
The external-input release gate remains closed. This is a limited advisory
review, not a complete vulnerability inventory. Independent publisher
authentication of the AAR and source equivalence remain unverified.

## Diagnostic dependency baseline (2026-12-09)

Both APK CI runs for `3c83410` succeeded (DEV 48348531406, TEST
48348531379). They reported the same SHA-256 for each of these published
artifacts in all applicable diagnostic classpaths:

- `org.jetbrains.kotlin:kotlin-stdlib:2.4.21`: `bd8250210584cb659847dce9cda660f8e9906e5def7fbebcea93dc6dcb6a88a3`
- `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0`: `d1d75aa01dffbb4d1c520e67e4c4e7f5f6174718e7cb4632412503f2f0e604fa`
- `io.github.dokar3:quickjs-kt-jvm:1.0.18`: `b2267ce5e9186c5815747e3849af1bb9632d93c707100c963adf7653d24eb7d3`

The diagnostic classpath task now rejects changes to these coordinates,
duplicate or missing observed artifacts, and mismatching digests. These
are trust-on-first-observation values, not independently authenticated
publisher signatures. Direct retrieval of Maven Central checksum and
signature files was unavailable through the review tool. No broader
Gradle dependency-verification coverage is claimed.

The locally rebuilt Android AAR hashes differed between DEV and TEST
(`6d82f78460d4010f48bf8b68bd66479e9c627d09f7296e85602f244716ec403a`
and `22dcfe7486beaf6a37541baa180c9d10ffddb0af546438fab20452a8ea84def1`).
Do not pin either rebuilt archive globally: repeatable-build equivalence
has not been established. The original AAR digest and exact candidate
JNI verification remain mandatory. The cause of the observed difference
has not been established by this review. Independent publisher
authentication, wider transitive dependency review and the external-input
release gate remain open. No runtime behavior or playback integration
changes are made.

## Publisher evidence and repeat-build observation (2026-12-10)

DEV 48358409555 and TEST 48358409415 at `bbf2899` reported identical
rebuilt AAR SHA-256 `5756093311dc85c0782eafd9f81b7b6bda4e18f7ef1495833e0b04f13c146a91`
and JNI SHA-256 `fccbff2b62edcd04dfc5e85524c2740a8543db66f97fa756242e64448fb02494`.
Both confirmed exact prepared AAR resolution and final APK JNI bytes.
This is a successful two-build comparison, not universal reproducibility.

The isolated publisher evidence run 48366605418 at `e8d3f1a` retrieved
the detached AAR signature; the .sha256 sidecar returned HTTP 404.
The downloaded signature matches the report's evidence SHA-256
`b1bd1255a5e1b1cab7d6565eb5708f19dd389b251a44691d6064d8bd4ef207f3`.
Local GnuPG packet inspection found a version 4 RSA signature, SHA-512
digest algorithm and claimed issuer key ID `7774684F6ED0BF89`.
There is no issuer fingerprint subpacket. The evidence collector now
records claimed key IDs separately from fingerprints.

A short or long key ID is not proof of key ownership. The GitHub
release commit uses GitHub's web signing key; that signature cannot
authenticate a different Maven signing key. No independently authenticated
publisher fingerprint or public key has been established in this review.
The detached signature has not been cryptographically verified against
the actual AAR. No new trust anchor is installed, and the original digest
pin and external-input release gate remain unchanged.

## Source-built Android wrapper (pending CI)

The diagnostic APK jobs now compile the pinned QuickJS-KT common, JNI and
Android Kotlin sources using a downstream minimal Kotlin Multiplatform JVM
build with the Android loader, and combine its classes.jar and upstream
consumer rules with the independently built ARM64 JNI. The upstream
Gradle/publication scripts and published Android AAR are not used by the
APK jobs. The local coordinate remains exclusive; there is no legacy
prepare command or remote AAR fallback. Existing upstream licenses and
attribution remain in the application assets. The desktop JVM artifact
remains a separately hash-pinned unit-test dependency, not an APK input.

Source identity, evidence hashes, archive shape, resolved AAR bytes and
final JNI bytes are checked. The compiler, Gradle plugins and dependencies
are still part of the trust chain. The new path requires successful
compilation, R8, APK CI and a fresh on-device diagnostic run before it can
be described as validated. No external script execution or resolver
integration is enabled.

## Source-built wrapper device validation (2026-12-10)

At `e379792`, DEV 48529022256, TEST 48529022486 and native 48529022268
succeeded. Both APK jobs ran 16 packaging tests and reported identical
source-built Kotlin classes, AAR and JNI SHA-256. The packaged JNI and
resolved local AAR checks passed.

Device log from ARM64 Android SDK 37, exported 18:11:21 on 2026-12-10:
ordinary and post-watchdog probes both reported flags 1023/1023;
watchdog death was confirmed in 8210 ms, recovery in 1074 ms. A full
12-cycle stress run passed in 20177 ms. Post-cycle PSS ranged from
19707 to 19767 KiB. This is evidence for these fixed diagnostics,
not a proof of arbitrary-input safety or persistent-process leak freedom.

The next local diagnostic contract exposes only closed scalar results
for the existing enum of bundled fixtures. It does not accept scripts,
bytecode, host objects, credentials, URLs or native handles. Runtime
failures and cancellation propagate, and every evaluation uses the
existing bounded fresh-runtime helper. No playback integration or
external-input gate change is authorized. The new typed contract
requires its own CI verification.

## Closed diagnostic outcomes (pending CI)

The existing immutable fixture API now returns a typed success or a closed
engine failure (interrupted or engine error). Native handles, error messages
and stack traces are not returned. Caller cancellation, coroutine deadlines
and unexpected failures still propagate. An activity check before evaluation,
after evaluation and before mapping an engine error prevents a cancelled
caller from treating an ordinary return as a usable result. The existing
fixed interruption and exception-recovery probes exercise the failure mapping.
The regression for a cancelled caller and subsequent fresh request is a JVM
test, not evidence of immediate Android native cancellation or Binder death.
No new fixture source, request fields, external input or resolver capability
is introduced. The isolated worker watchdog and all resource limits remain
unchanged.

## Diagnostic worker rejection handling (pending CI)

The watchdog receiver now recognizes the worker's existing closed failure
envelope after the same sender, challenge and payload checks. Explicit
rejection completes the diagnostic as failed instead of waiting for a
watchdog death that might never occur. DeadObjectException during Binder
link/send is classified as worker death, never as watchdog success.
The readiness mask, death window, ordinary diagnostic pass conditions,
request schema, watchdog deadline and worker isolation are unchanged.
The added JVM test checks the failure-envelope classification; real
Android Binder scheduling and the new rejection path remain untested on
a device. No new worker command or external input is introduced.

## Diagnostic connection cleanup (pending CI)

Android Context.bindService documentation requires unbinding after an
attempt even on false or SecurityException. The diagnostic client now
releases every attempted connection exactly once, including cancellation
and operation failure. It unlinks a registered death recipient before
unbinding; an unlink exception cannot skip unbinding. Cleanup exceptions
are reported without raw exception details, and a completed successful
diagnostic is downgraded to CLEANUP_FAILED if cleanup fails. Earlier
failures and caller cancellation are preserved. The JVM regressions cover
the cleanup helper, not real Android service release or process death.
No worker commands, external inputs, runtime limits or playback
integration are changed.

## Canary identity and cleanup checks (pending CI)

The normal app now opens its generated empty diagnostic canary without
following symbolic links, applies permissions to its open descriptor,
and verifies regular-file type, owner, size, one link and exact 0600
permissions. The original descriptor remains open through the probe.
Both descriptor and pathname metadata must match the initial snapshot
after the reply. A missing or replaced canary fails the diagnostic.
A close or deletion failure downgrades a passing result and is logged
without raw paths or exception data. These are endpoint checks, not
proof that no transient modification happened between samples.
The JVM tests exercise metadata comparison; actual Android filesystem
operations require device validation. The worker request and runtime
remain unchanged, and the external-input gate remains closed.

## Diagnostic baseline checkpoint (2026-12-11)

The final local diagnostic candidate is `378a9e2` (DEV Unstable 2464).
DEV 48742096881 and TEST 48742096818 completed successfully. Both jobs
reported 16 packaging tests, two 32/32 native lifecycle runs, matching
source-built classes/AAR/JNI digests and verified APK JNI bytes. The DEV
job also confirmed the production runtime has no QuickJS-KT dependency.
This closes the CI-pending status of the preceding diagnostic changes.

Device evidence: `capsule-logs-2026-12-11_15-50-36.txt`, ARM64 SDK 37,
build `378a9e2`. Startup self-test passed with 1023/1023 in 1146 ms.
Watchdog death was confirmed in 8177 ms and the fresh recovery succeeded
in 1026 ms. Post-watchdog self-test passed with 1023/1023. Manual stress
completed 12/12 cycles in 19872 ms, reason NONE. Post-cycle PSS ranged
19735–19801 KiB (66 KiB spread). Median warm runtime creation was
0.826 ms; median ten fixed evaluations was 3.124 ms. No diagnostic
cleanup failure was reported in this log.

Decision: retain this candidate as the validated local diagnostic baseline
and stop adding incremental diagnostic features without a demonstrated
defect or a new test requirement. The successful ordinary lifecycle and
watchdog recovery do not prove the actual Android rejection, failed-bind,
filesystem replacement, or cancellation-race paths on this version.
The memory samples are not a persistent-process leak test or peak usage
measurement. Publisher authentication and arbitrary-input safety are not
established. No remote script, playback resolver, client configuration,
or external-input release gate is enabled. Future authorized integration
work should have a separate contract and acceptance criteria; the local
diagnostic baseline is not a production extractor.

## Local integration consumer acceptance contract (pending CI)

The next phase starts in the JVM test source set only. The validated
Android diagnostic implementation and production resolver are unchanged.
A separate consumer collects the existing five fixed local operations,
checks each exact typed result, and publishes one complete immutable
record only after all five pass. Engine errors and interruptions are
distinct closed failures; invalid results fail immediately. A 10-second
coroutine deadline bounds the batch at suspension points, not a native
hard deadline. Caller cancellation propagates. The elapsed time records
the whole local batch, including wrapper initialization, and is not a
playback performance measurement.

Acceptance criteria for this step: real fixed local runtime completes the
full typed record, wrong types/values fail closed, engine failures discard
partial results, and caller cancellation does not publish success.
The tests run through the existing QuickJsRuntimeProbeTest CI selection.
The timeout branch itself and Android IPC integration require separate
verification. The consumer is test-only and does not add worker commands,
external JS, credentials, network access, or playback integration.

## Local consumer deadline regression (pending CI)

DEV 48782851793 and TEST 48782851606 at `066975d` succeeded.
The consumer's JVM-only deadline may now be shortened for regression
tests, but not disabled or increased beyond 10 seconds. Tests cover a
suspended second operation timing out after a valid first result, cleanup
of that suspended operation, recovery on a fresh fixed-runtime batch,
propagation of an enclosing caller deadline, and rejection of invalid
budget values before evaluation. These are coroutine tests, not evidence
that a deadline forcibly interrupts native execution. The Android worker,
runtime limits, IPC, external-input gate and production resolver are
unchanged. No additional dependencies are introduced.

## Fixed local IPC result evidence (pending CI)

DEV 48787688952 and TEST 48787688936 at `c8f2f26` succeeded.
The ordinary isolated self-test now transfers the exact five existing
local fixture results as a small versioned primitive byte array. The
worker collects actual typed results from the unchanged fixture source,
publishes the record only after all values pass, and includes it only
in a complete successful response. The parent compares the whole record
against the fixed expected encoding without decoding arbitrary values.
The previous ordinary success envelope is no longer sufficient for
success; the request schema, watchdog readiness/rejection envelopes,
sender/nonce checks, metrics, hard deadline and canary checks are
unchanged. No additional evaluation or worker request is introduced.
JVM regressions cover exact encoding, missing/short/long records and
single-byte mutations. CI and actual Android Binder transport of this
new success envelope remain to be verified. No remote script execution
or playback resolver integration is enabled.

## Local IPC checkpoint and bounded metadata experiment (pending CI)

DEV 48936961775 and TEST 48936961787 at `86830ed` completed
successfully (DEV 2468). ARM64 SDK 37 device log exported
2026-12-12 13:27:31: startup flags 1023/1023, watchdog death 8223 ms,
recovery 1155 ms, post-watchdog flags 1023/1023, stress 12/12 in
20343 ms. Post-cycle PSS 19872–19947 KiB. Successful diagnostic
responses require the fixed typed record, so this validates its
ordinary Android transport. It does not establish arbitrary-input
safety, all failure paths, peak usage or persistent-process leak freedom.

A separate experimental metadata operation accepts only an enum of
bundled synthetic JSON documents. QuickJS parses the fixed documents;
the Kotlin consumer accepts only bounded title, artist and integer
duration fields with an exact schema, rejects control characters,
empty text and invalid types, and trims accepted text. Malformed JSON
returns a closed engine failure; cancellation propagates. The existing
JSON serialization dependency is reused. The JVM regressions cover
valid and Unicode metadata, schema errors, malformed JSON and recovery.
No existing self-test, startup, IPC, worker commands or playback
resolver is changed. The new operation is not called by the Android
worker and has no external data or script entrypoint. This is a local
metadata prototype, not a production stream extractor.

## Isolated worker metadata gate (pending CI and device validation)

DEV 48942033496 (#2469) and TEST 48942033498 (#2546) at `bca6e3b`
completed successfully. The ordinary isolated self-test now checks all nine
fixed metadata documents and repeats a valid document after the rejected
cases. The existing LOCAL_FIXTURES flag and scalar record are published
only when both fixed scalar and metadata checks succeed. No protocol
fields, accepted request types, expected bitmask or watchdog deadlines
change. The metadata remains inside the isolated worker; no actual media
records, external documents, credentials, URLs or scripts enter this path.
The JVM regression exercises the same gate and verifies propagation of
caller cancellation and fresh recovery. It does not establish Android
native cancellation behavior. Ten additional fresh runtime evaluations
increase diagnostic-only work; verify elapsed time and PSS on the physical
device before accepting the change. Production playback, dependencies and
the external-input release gate remain unchanged.

## Versioned isolated metadata evidence (pending CI and device validation)

DEV #2470 (48946086988) succeeded at `84395ec`; TEST #2547
(48946087015) failed before application compilation because Gradle could
not resolve the pinned Kotlin multiplatform plugin 2.4.21. The cause of
the repository resolution failure is not established; no pin is changed.

The worker now returns a version-2 fixed diagnostic record combining
the previous five scalar results with the two actual accepted synthetic
metadata records, only after all nine fixtures and fresh recovery pass.
The parent validates exact expected bytes, the versioned Bundle key and
the existing sender, nonce, status, mask and metrics checks. Old scalar-only
records and malformed/truncated/modified records fail closed. No decoder,
new command, external source, media identifier or credential is introduced.
The runtime evaluation count, bitmask and watchdog limits remain unchanged.
The pure Kotlin validator rejects unpaired UTF-16 surrogates, preserves valid
pairs and has regressions for text bounds, duration bounds, wrong JSON types,
record field order and the full versioned envelope. No new dependencies.
The production resolver remains untouched and the external-input release
gate remains closed. Device transport and performance require fresh evidence.

## Experimental Android integration contracts (pending CI/device validation)

Both APK workflows at `dfea3f3` succeeded (DEV #2471, TEST #2548).
Device log exported 2026-12-12 21:49:49 (ARM64 SDK 37) recorded
1023/1023 on startup and after watchdog death (8164 ms), recovery in
1090 ms, and 12/12 stress cycles (20995 ms). Post-cycle PSS was
20112–20451 KiB. The existing v2 exact-record check passed on device.
This establishes synthetic diagnostic transport only.

The scalar consumer previously present only in JVM tests is now shared
with the experimental Android worker. A separate closed metadata batch
consumer distinguishes invalid results, engine errors, interruption and
its own coroutine deadline internally. Both batches discard partial
records, require active callers and exact expected results; metadata
also requires successful fresh recovery. Scalar worker batch budget
is 3000 ms; metadata batch budget is 4000 ms. These are suspension-point
deadlines, not replacement native interrupts. The independent 8000 ms
worker watchdog, per-runtime CPU/memory bounds and existing v2 wire
record and bitmask are unchanged. No additional runtime evaluations,
dependencies, external input or production resolver capability.
Five new JVM regressions cover unexpected failures, failed recovery,
deadline cleanup, parent cancellation and invalid budgets. The
external-input release gate remains closed; device timing, source
provenance and native audit limitations remain.

## Local differential metadata verification (pending CI/device validation)

At `0224ece`, DEV #2472 (48988610955) and TEST #2549 (48988610904)
both succeeded. The experimental Android metadata batch now compares
the QuickJS parse/serialize path to the Kotlin JSON parser on exactly
the same closed synthetic fixture catalogue. The reference result must
also match the existing independently specified typed expectation;
an unexpected reference result fails the entire batch. The scalar schema
validator is deliberately shared between both parser paths, so this is
a differential JSON parsing check, not an independent validator or a
comparison against the production extractor.

Five additional rejected fixtures cover non-object roots, null fields,
fractional duration, oversized title and nested fields. This increases
the fixed diagnostic batch from 10 to 15 QuickJS evaluations (including
fresh recovery); device latency/PSS and the existing four-second batch
deadline must be rechecked. The v2 IPC payload and expected mask are
unchanged. No external documents or executable input, stream URLs,
credentials, new IPC requests, dependency changes or resolver integration
are introduced. The external-input release gate remains closed.

## Closed synthetic track descriptions (pending CI/device validation)

At `f8bcce2` both DEV #2473 (48990494512) and TEST #2550
(48990494457) succeeded. The isolated diagnostic now includes a
separate typed track-description batch, using immutable synthetic
audio (Opus) and video (VP9) descriptions. The exact schema includes
bitrate, sample rate/channel count or dimensions/frame rate, with
closed fixture-specific codec and numeric bounds. The Kotlin and
QuickJS paths must match fixed expected values; wrong types, extra
fields, invalid bounds, unknown codecs, malformed documents and failed
fresh recovery reject the batch. The shared validation and the small
fixture catalogue do not establish production format support.

The batch has a 2000 ms coroutine deadline and adds nine fresh runtime
evaluations including recovery; the existing 8000 ms independent
worker watchdog and runtime limits are unchanged. The v2 diagnostic
wire record is unchanged: track results are checked within the worker,
not transported as separate evidence. Four new JVM regression tests
cover typed results, mismatches, recovery, cancellation and bounds.
No new dependencies, external input, URL resolution, playback or
credential access is introduced. Device timing and the existing
external-input security release gate remain open.

## Version 3 closed media evidence (pending CI/device validation)

At `db640da`, DEV #2474 (48992394241) and TEST #2551
(48992394252) succeeded. The existing diagnostic worker now includes
the actual accepted synthetic audio and video descriptions in its
version-3 record, after every scalar, metadata and track check passes.
The parent compares against independent golden wire bytes, not a record
generated by the worker serializer. Codec IDs are stable explicit
integers. Nine fixed-width integers add 36 bytes to the previous
record; older keys and records, wrong codec IDs, changed properties,
missing bytes, trailing bytes and single-byte mutations are rejected.
No generic decoder, new request fields, new evaluation or dependency
is introduced. Existing nonce, UID, isolation, metrics, expected mask
and watchdog checks remain unchanged. No external input, stream
resolution or playback integration is enabled. The native audit and
external-input gate remain open; CI and Android v3 transport require
fresh validation. Prior device timing was for v2 before the expanded
metadata and track batches; it cannot establish current latency.

## Device v3 evidence and playback error presentation (pending CI)

Device log 2026-12-13 13:16:33 for `41fa687` recorded 1023/1023,
watchdog death 8202 ms, recovery 1113 ms, stress 12/12 in 22206 ms,
and post-cycle PSS 20857–20941 KiB. Diagnostic work completed before
the subsequent audio errors. This verifies fixed synthetic v3 transport,
not real playback or external JS safety. The session summary reported
4 refusals in 9 opens; the log also showed an access stop with
ROUTE_REFUSALS and 6238 ms remaining. No causal link to QuickJS is
established.

The playback error dialog now distinguishes typed route cooldown,
server challenge, rate limit and ambiguous HTTP refusal instead of
presenting all as generic failures. Copyable diagnostics are limited
to codes, enums, the recorded remaining interval and bounded class/frame
fingerprints, not exception messages, URLs or response contents.
English and Russian strings are supplied; other locales use default
resources. This is presentation only: no alteration to access policy,
retry eligibility, automatic queue navigation or network requests.
No dependency or QuickJS runtime changes.

## Diagnostic energy isolation (pending CI/device validation)

At `5928089`, DEV #2476 (49076135643) and TEST #2553
(49076135661) succeeded. The 2026-12-13 13:50:04 device log
recorded 0 refusals in 47 audio CDN opens, 1023/1023 diagnostic
flags, 12/12 stress cycles, and a 6450 ms video first frame.
The automatic diagnostic overlapped initial audio preparation:
2227 ms elapsed, 831 ms worker CPU. This is measured work,
not proof of the cause of sustained heating.

Enabling debug logging no longer starts a QuickJS worker during
application initialization. All three diagnostics are now explicitly
initiated from DebugSettings, including a new ordinary self-test
button. Android thermal status (API 29+) is sampled at diagnostic
entry, before watchdog recovery, and before each stress cycle.
SEVERE or higher prevents further diagnostic work; a thermal-aborted
stress batch is not recorded as success. Unknown status is logged
as unknown, never as an actual temperature. No continuous polling,
automatic restarts, new network activity or weakening of watchdog,
IPC or runtime checks. Existing work may finish its bounded current
cycle before the next thermal check. English/Russian labels and
thermal/admission source regressions added. No new dependencies.
The production playback path remains unchanged; external-input
release gate and native audit remain open.

## Wrapper compile dependency gate (pending CI)

At `3e4e849`, DEV #2477 (49078929166) and TEST #2554
(49078929178) succeeded. The separately built Kotlin Android wrapper
now checks the actual JVM compilation artifacts for Kotlin stdlib
2.4.21 and coroutines-core-jvm 1.11.0 before compileKotlinJvm.
It reuses the already observed APK dependency SHA-256 pins, rejects
missing, duplicate, changed-version or modified tracked artifacts,
and emits sorted evidence included in the wrapper checksum manifest.
The local AAR packager independently requires the exact two-entry
report; malformed, missing, reordered, changed or tampered evidence
fails closed. Synthetic packaging regressions cover these cases.

This closes a gap between the earlier APK dependency check and the
source-built wrapper compilation. It is not complete Gradle dependency
verification: compiler/plugin binaries, other transitive dependencies,
publisher authentication and additional source-input security review
remain open. The build evidence is not an attestation from an independent
trusted builder. No dependencies, native engine revisions, playback
logic, IPC or external-input release gate are changed. The new Gradle
task and packaging flow need successful CI before claiming validation.

## Independent binary protection validation (pending CI)

At `3c49011`, DEV #2478 (49082239030) and Native Security #27
(49082239017) passed. TEST #2555 (49082239005) failed resolving the
Kotlin multiplatform plugin marker before wrapper compilation, not at
the new dependency hash gate. The downstream wrapper settings now
map exactly the existing pinned plugin ID/version to its Kotlin
Gradle plugin module; no version change, new repository or fallback
to a published Android wrapper is introduced. This is a targeted
attempt to address marker resolution, not a guarantee of repository
availability. Plugin artifact provenance remains open.

The packaging code independently checks the actual ELF64 AArch64
shared object's bounded program header table, load segment file
bounds, non-W+X loads, non-executable stack, nonempty GNU_RELRO,
dynamic termination, immediate binding and absence of text-relocation
flags. It rejects a program interpreter in the JNI shared library.
Native CI runs the binary check as well as the existing readelf checks;
candidate validation repeats it before packaging and APK verification.
Tests use non-executable synthetic ELF structures and reject corrupt
headers, missing protections and modified binaries even with matching
evidence hashes. These checks do not prove native memory safety,
segment mapping correctness, publisher authenticity or the absence
of all vulnerabilities. No app/runtime/IPC or network changes,
new dependencies or authorization for external script execution.

## Native host-capability denial (pending CI/device validation)

At `03191c6`, DEV #2479 (49098573077), TEST #2556
(49098573101) and Native Security #28 (49098573060) all passed.
Review of the pinned wrapper's JNI entrypoints and Kotlin call sites
showed that the no-host-bindings policy previously relied on the
diagnostic caller never registering bindings or a module loader.
The source-only overlay now rejects module-loader initialization
before allocation of the JNI globals, rejects synchronous/asynchronous
function and object registration before inspecting caller arguments,
and rejects explicit module-mode source compilation and evaluation.
Existing binary object denial remains intact. No JNI ABI changes.
All new guards use exact, unique anchors in the pinned source.

The on-device SOURCE_ONLY gate now requires explicit refusal of
inert local binding canaries, module loader creation, module-mode
operations and the existing locally generated benign bytecode,
followed by proof that the canary globals are absent and ordinary
scalar evaluation still works. The expected mask (1023) and wire v3
are unchanged; a failed check prevents success and further tests.
The desktop JVM still uses the upstream binary, so these new native
negative checks must be verified on ARM64 Android. The extra fixed
operations and one rejected initialization require fresh timing and
lifecycle validation. No external code, network, real media data,
resolver integration or new dependencies. These are defensive
capability restrictions, not a comprehensive JNI memory safety audit.
The external-input release gate remains closed.

## Native initialization and resource ceiling (pending CI/device validation)

At `2389fb3`, DEV #2480 (49133544191), TEST #2557 (49133544210)
and Native Security #29 (49133544201) completed successfully.
The ARM64 Android SDK 37 device log exported 2026-12-14 13:28:34
recorded flags 1023/1023, 1018 ms ordinary probe, watchdog death
8147 ms, recovery 1170 ms, 12/12 stress cycles in 22167 ms, and
post-cycle PSS 20074–20154 KiB. All diagnostic thermal samples
were status 0. That is finite diagnostic evidence, not proof of
sustained playback energy efficiency.

The source-only JNI overlay now installs the existing 8 MiB JS heap
and 256 KiB stack ceilings immediately after JS_NewRuntime returns,
before context creation. Native setters reject zero, negative and
above-ceiling values, and pending-job cleanup cannot restore a stack
above the same ceiling. JNI GC, memory usage and limit setters return
on null runtime/globals rather than dereferencing them. This is not
validation of arbitrary nonzero native handles. The pinned Kotlin
wrapper receives matching default heap reporting, checks each of the
four initialization handles for zero and updates limit properties
only after successful native calls. Its reviewed source diff is
included in the existing jni.patch evidence alongside the C overlay.
Native initialization itself necessarily precedes the heap limit;
non-QuickJS native allocations are not bounded by the JS heap ceiling.

The Android SOURCE_ONLY gate now verifies the initial native memory
limit, rejects three out-of-policy values for each setter, checks
that limits are unchanged, and verifies ordinary scalar evaluation
after those refusals. IPC v3, flags 1023, independent watchdog,
dependencies and playback remain unchanged. The extra fresh runtime
requires device validation. The upstream desktop JVM tests are not
evidence of these Android-only changes. Full native safety,
interruption/lifecycle and transitive provenance review remain open;
external input and resolver integration remain prohibited.

## Resource ceiling build repair (pending CI)

At `16e4dac`, Native Security #30 (49240757647), TEST #2558
(49240755660) and DEV #2481 (49240755681) failed. The native job
reported a Python SyntaxError at the new include anchor in patch_jni.py,
before any native compilation. The quoted include anchor is corrected.
All 20 insert/replace anchors were also checked sequentially against
the exact pinned JNI, module-loader and Kotlin wrapper source files.
The build script now parses the four local Python build/packaging
scripts before checking the NDK or fetching upstream sources.

This is a build repair, not new runtime validation. All resource
ceilings and prior source-only restrictions are retained. The corrected
overlay requires successful CI and device testing; cancellation and
native lifecycle review remain unfinished. No changes to playback,
network, dependencies or licenses.

## Interrupt and cleanup hardening (pending CI/device validation)

At `a3ffe75`, DEV #2482 (49276176699), TEST #2559 (49276176715)
and Native Security #31 (49276176772) passed. No device evidence for
the resource-ceiling changes has yet been received.

The pinned wrapper's interrupt state previously used volatile fields
shared by native evaluation and cancellation. The overlay now uses
C11 atomics with sequentially consistent operations, initializes each
atomic explicitly, checks monotonic clock failure, and avoids signed
overflow in deadline arithmetic. Positive native deadlines in the
source-only build are capped at 500 ms. The compiled Android Kotlin
wrapper defaults to 500 ms and rejects nonpositive or greater values;
the native zero reset remains reserved for the idle lifecycle.
Closing a Kotlin runtime no longer permits a subsequent reset to
clear its close interrupt. Source-only JNI detaches the promise
rejection tracker before releasing globals. These changes are not a
general proof of handle lifetime or arbitrary concurrent reset/free
safety; callers must still serialize reset and own state lifetime.

The existing independent ASan/UBSan/LSan host tests now link the
patched interrupt implementation and require 16 cycles of threaded
request/poll, deadline interruption, reset, normal evaluation and
cleanup in each build policy. These are not ThreadSanitizer tests.
The device gate additionally checks rejected timeout settings and
recovery on the same runtime after deadline interruption. Host and
device inputs remain fixed local fixtures only. The existing
jni.patch evidence now includes the two common interrupt files.
IPC v3, independent watchdog, heap and stack limits, dependencies,
licenses and playback remain unchanged. The deadline is not a
guarantee for every native operation; the independent watchdog stays
essential. External scripts and resolver integration remain prohibited.

## ARM64 diagnostic regression and R8 JNI constructor repair (pending CI)

At `efad40c` all three CI workflows passed (DEV #2483, TEST #2560,
Native Security #32). The device log exported 2026-12-15 13:41:49
recorded flags 56/1023 (isolation bits only), 279 ms ordinary probe,
8217 ms watchdog death, failed 473 ms recovery and two stress
attempts stopped at cycle 1 (0/12). All recorded diagnostic thermal
samples were status 0. Playback remained separate (0/31 CDN refusals).
The previous service exception handling loses intermediate runtime
bits if a later runtime stage throws, so flags 56 cannot establish
which JNI call failed.

Review identified a concrete missing R8 rule: the pinned JNI
cls_memory_usage and method_memory_usage_init look up the exact
MemoryUsage class and 26-long constructor, which upstream consumer
rules do not preserve. The recently added resource-ceiling gate uses
this API for the first time. The application now keeps that exact
class/constructor. This is a plausible cause of the device regression,
not proof of the cause; the log has no native exception detail.

The closed stage runner retains completed bits when a stage fails or
throws an ordinary exception/LinkageError, stops before later stages,
and propagates cancellation. Added JVM regressions for these paths
and the native memoryUsage getter. JVM tests do not prove R8 or
Android JNI behavior. The expected mask, wire schema, all restrictions,
and independent watchdog remain unchanged. No raw exceptions, new
IPC fields, external scripts, resolver or playback changes. Device
diagnostics must pass before claiming recovery.

## Verified device recovery and final APK JNI contract (pending CI)

At `631e03f`, DEV #2484 (49481703000) and TEST #2561
(49481703071) passed. The ARM64 SDK 37 device log exported
2026-12-15 14:54:52 confirms flags 1023/1023, ordinary diagnostic
996 ms, watchdog death 8184 ms, recovery 1020 ms, and first
12/12 stress batch 20502 ms. First batch post-cycle PSS
19868–20752 KiB, all diagnostic thermal samples status 0.
Playback remained separate (0/24 CDN refusals, 6008 ms first
video startup, 346 ms cached reopen, terminal access denial
skipped without transport retry). This supports recovery after
the R8 keep-rule change, not an independently captured native
exception or long-duration energy measurement.

Both APK workflows now inspect actual final DEX class definitions
using the Android SDK dexdump tool (no execution). Exactly one
QuickJs class, one MemoryUsage class and its public nonstatic
26-long constructor must exist; a mapping file or string reference
alone is insufficient. The existing ELF and exact JNI byte checks
remain required. Regression fixtures cover class/constructor
identity, signature, access and duplicate class observations.
The full observed JVM wrapper compile classpath is now hashed,
recorded in a sorted bounded evidence manifest, checked during
packaging and logged for cross-CI comparison. Existing two pins
remain mandatory; newly observed entries are NOT automatically
trusted or authenticated. This does not cover every compiler/plugin
or toolchain dependency, and the SDK inspection itself is not an
independent audit of the APK. No new dependencies, external script
support, IPC changes or playback changes. The release gate stays closed.

## Bounded wrapper plugin resolution retry

At `4f51ef5`, TEST #2563 (49509484708) passed; DEV #2486
(49509484758) failed resolving the pinned Kotlin Gradle plugin
2.4.21 during wrapper configuration, before APK compilation.
The same failure occurred on earlier attempts of identical parallel
builds. The source build now allows at most three attempts for
that exact resolution error, with 10/20 second backoff. It refuses
partial wrapper outputs and does not retry unrelated failures.
No repository, version, dependency pin, checksum, runtime or playback
policy changes. This is a bounded resilience measure, not a guarantee
that the remote dependency will be available. CI verification pending.

## Complete observed compile classpath and JNI ABI verification (pending CI)

At `c951431` DEV #2487 (49513161486), TEST #2564 (49513161307)
and Native Security #34 (49513161288) all passed. At `0498fbb` the
independent DEV (49493071607) and TEST (49493071661) wrapper builds
logged the same three compile coordinates and SHA-256 hashes, including
`org.jetbrains:annotations:23.0.0` (7b0f19724082cbfcbc66e5abea2b9bc92cf08a1ea11e191933ed43801eb3cd05).
Both final DEX inspections passed. The full compile classpath is now
an exact allowlist in Gradle before compilation and independently in
packaging. Extra, missing, changed or duplicate artifacts fail closed.
These are observed-byte pins, not publisher authentication or complete
compiler/plugin/toolchain provenance.

The final DEX check now covers the six QuickJS-owned classes named by
the pinned generated JNI lookup source, all 31 native declarations
from QuickJs.jni.kt, the six callback descriptors, constructors and
six named instance fields. It requires actual class/member definitions
and appropriate instance/native access flags, not merely strings or
R8 mapping entries. Tests exercise missing, renamed, incorrectly typed
and duplicate entries. Platform and Kotlin standard library JNI lookups
are not covered by this app-owned ABI check. This is not an independent
audit of JNI implementation safety. No runtime, IPC, external scripts,
resolver, access policy, dependency versions or playback changes.
The external-input gate remains closed.

## Native data boundary and compiler evidence (pending CI/device validation)

At `08e9346`, Native Security #35 (49520490368), TEST (49520490323)
and DEV (49520490359) passed, including the expanded final DEX ABI
and the exact three-artifact compile classpath.

The source-only JNI compile and evaluate entrypoints now reject null
or oversized source/filename strings before conversion (65536 UTF-16
code units for source, 256 for filename). The shared JNI string
conversion helpers also cap Java strings at 65536 UTF-16 units and
UTF-8/WTF-8 results at 256 KiB before temporary allocations. This
bounds these particular native conversion buffers, not all native
allocations. No change to Unicode, NUL or bytecode policy. The unused
Java-to-JS function handle invocation is rejected before touching any
handle or argument array; normal internal JS calls are unaffected.
The existing local diagnostic gate now checks refusal of oversized
locally generated whitespace by both compile and evaluate, then
continues normal arithmetic. Android validation remains required.

The native build and candidate evidence validation now check all 31
defined exported QuickJs JNI symbols against the reviewed DEX native
method names, not merely the bytecode denial entrypoint. This is a
symbol-name/visibility check, not validation of machine-code ABI
semantics or other exports. The wrapper build records separate
compiler runtime classpath coordinates and SHA-256 hashes, requiring
the expected compiler coordinate; packaging validates the bounded
inventory format and its checksum. It does not yet authenticate or
pin the compiler artifact hashes. No new libraries, changes to
playback, external JS, account data, network, or resolver integration.
The existing closed diagnostic-only gate and independent watchdog
remain in force.

## Compiler classpath freeze and final APK quarantine (pending CI)

At `c48ae0f` Native Security #36 (49532958766), DEV #2489
(49532958730) and TEST #2566 (49532958756) completed successfully.
Both APK jobs logged exactly the same 14 compiler classpath coordinates
and SHA-256 digests. The wrapper's compiler configuration is now checked
against those exact observed bytes before compilation, and packaging
independently rejects any altered, missing, duplicate or additional
compiler evidence, even when its manifest has been rehashed. The
three-artifact wrapper classpath pin remains unchanged. Observed-byte
pins do not authenticate publishers, verify every Gradle plugin before
execution, or cover the entire host toolchain.

The existing compiled APK identity verifier (used by DEV, TEST and
release security checks) now additionally enforces the experimental
worker's non-exported, isolated-process declaration, exact service and
process names, no intent filter or external service, and absence of
other components assigned to that process. DEV/TEST must contain only
the expected ARM64 QuickJS native library; production must contain
neither the worker declaration nor a libquickjs.so native entry.
The parser now reads typed aapt boolean attributes. Regression tests
cover isolation and production native exclusion. These are final APK
metadata checks, not proof of runtime sandbox safety or absence of
every possible renamed native library.

The preceding native string and function-handle restrictions still need
on-device evidence; no new diagnostic operations are added here.
Release remains diagnostic-free. External input remains prohibited;
no resolver integration, arbitrary JavaScript, transport policy,
dependency versions or player/UI changes. Remaining independent
review areas include publisher trust, Gradle plugin bootstrap/toolchain,
native memory safety and actual device validation. Do not treat CI
success alone as authorization to open the external-input gate.

## Device-validated baseline and initialization failure hardening

At `24483bf`, DEV #2490 (49537708433), TEST #2567 (49537708532)
and Native Security #37 (49537708679) completed successfully.
Device export 2026-12-15 19:39:13 (ARM64 SDK 37, devRelease)
recorded three successful ordinary probes (1092, 1171, 996 ms),
watchdog death 8169 ms and recovery 1170 ms, and three complete
12-cycle stress batches (22140, 22198, 22416 ms; 36/36 total).
This establishes that the accumulated diagnostic restrictions worked
on that device in this session. CDN summary 0/31 refusals, separate
from QuickJS. The device has not exercised external script input.
No long-duration energy or native memory-safety guarantee follows.

Review of pinned JNI initialization identified unchecked mutex setup,
potential calls with missing class references, and MemoryUsage object
construction after a failed lookup. The source overlay now checks
initialization handles and class-array shape, checks mutex creation
before use, preserves pending exceptions, releases temporary local
class references and avoids replacing existing cached class references
until a replacement has been obtained. MemoryUsage returns immediately
on failed class/constructor lookup after unlocking. Kotlin initialization
preserves the original exception if cleanup also fails. The exact
modified source-file inventory includes the generated JNI source.
The source-built AAR must contain all six owned JNI class definitions
and the loader, before the independent final DEX ABI check.

These changes address specific failure paths, not every generated JNI
lookup, cache-concurrency hazard, native allocation or possible
sandbox escape. They require new CI validation; physical-device
evidence applies to the previous baseline. No added runtime fixtures,
external source, resolver, account data, network, access-policy,
dependency-version or playback changes. The diagnostic-only gate
remains closed. Independent reviewer and publisher/toolchain trust
are still outstanding; a chain of passing self-tests is not a
substitute for those reviews.

## Process-global native ownership and exception construction (pending validation)

At `fa7cafa` all three CI jobs passed: Native Security #38
(49542634914), DEV #2491 (49542634567), TEST #2568 (49542634566).
The latest physical-device evidence remains the earlier `24483bf`.
The new source-only library enforces one active native runtime per
process using an atomic admission flag, acquired before JS_NewRuntime
and released only after JS_FreeRuntime (or allocation failure). This
avoids overlapping ownership of the upstream process-global JNI
class/method/VM caches, rather than attempting to make those caches
support multiple independent runtimes. The existing worker runs
sequentially, so its normal lifecycle is unchanged. A fixed negative
check in the existing resource-limits stage rejects an overlapping
creation and continues with the original runtime. Existing recovery
stages then verify a new runtime can be opened after normal close.
No new IPC request, externally supplied code or caller data is added.

The wrapper's exception constructors now verify class and method
lookups before invoking JNI NewObject, return after pending exceptions,
and release temporary references on lookup failure. The generated
QuickJsException class lookup no longer calls NewGlobalRef with a
missing class. A standard IllegalStateException fallback is available
when the wrapper exception class is unavailable without a pending
VM exception. These are targeted changes to failure handling, not a
complete audit of every JNI call or proof of native memory safety.

Before changing the execution scope, remaining gates are independent
native/security review, publisher and Gradle/toolchain trust, and
device validation of the post-24483bf initialization/ownership changes.
The reviewed fixtures, resource limits, isolated process, watchdog,
bytecode and host-binding denials remain in place. Playback and
network access policies are untouched. No external JS or resolver
integration is authorized by this commit.

## Consolidated local diagnostic session (pending validation)

At `b79e59d` Native Security #39 (49548615868), DEV #2492
(49548615793) and TEST #2569 (49548615769) passed.
The fixed scalar, metadata and track report previously created 29
runtimes (5 + 15 + 9). Its report stage now uses one short-lived
runtime with a single enclosing 3-second wall budget, unchanged
native resource ceilings and the independent process watchdog.
All existing expected outcomes and the v3 wire record remain
unchanged. Invalid local JSON is followed by a valid operation in
the same runtime. Independent fresh-context recovery checks and
single-operation JVM regression entrypoints remain intact.
The scalar consumer's default maximum budget now matches the
existing 3-second worker budget, including cancellation checks at
entry and exit. A typed self-test report replaces the mutable
publication callback and cannot carry a partial result. Tests
exercise the actual consolidated local session against the independent
wire golden and cancellation before entry. JVM tests do not exercise
the patched Android native binary. Reduced initialization count is
not a measured battery or playback speed improvement.

This is an internal diagnostic-only interface, not an external
extractor API. No external source, bytecode, account data, network
or playback integration is introduced. The reviewed device baseline
is still 24483bf; new Android verification and independent security
and publisher/toolchain review remain required before changing scope.

## Device-validated frozen experiment and reproducible-output gate

At `47aba21` DEV #2493 (49559565263) and TEST #2570 (49559565721)
passed. Device log 2026-12-16 15:28:22 (ARM64 SDK 37, devRelease)
recorded flags 1023/1023, elapsed 925 ms, CPU 744 ms, and 12/12
stress cycles in 20637 ms, thermal status 0 throughout. Post-cycle
PSS ranged 20027–20226 KiB. Battery consumption and long-duration
memory stability are not established. Watchdog death was not repeated.

The final actual source-build preparation log in each APK build
(excluding preceding synthetic packaging tests) reported matching SHA-256:
- classes.jar: `4c3690141ae0011265f0fdeba794454163849b42240b4744055f0154615b8424`
- libquickjs.so: `b45d75edd743b0e1d8ea58951516cbbcaa2412b1638c955496e909001b1c4d88`
- source.aar: `df46edef40bf036e3aec6343d098e67c28a5010514feadcbe5239ae7c8e32f50`

The prepare-source CLI requires all three hashes to match before
creating the local Maven artifact. Existing source, dependency, ELF,
DEX and manifest checks remain. Rehashed but changed evidence cannot
pass. Tests cover missing, additional and changed output digests and
rejected packaging without creating a destination. This deliberately
freezes the native/wrapper outputs while allowing app-level changes.
Native/wrapper/toolchain changes require separate review of new hashes.
Runner changes may legitimately cause mismatches; investigate rather
than bypass. Matching builds establish reproducibility in these runs,
not publisher authentication or independent security audit.

No runtime, external scripts, resolver, network or dependency changes.
Independent native/security review and bootstrap/publisher trust remain
open. The external-input gate remains closed. Further execution-scope
decisions require independent review, not repeated self-tests.
