# QuickJS admission review — 2026-12-16

Decision: **GO for the frozen local diagnostic experiment; NO-GO for external
JavaScript or resolver integration.** This is a maintainer-side evidence review,
not an independent penetration test or external security sign-off.

## Evidence examined

- Reviewed experiment: `47aba2170af4355df5a6161a170f25b6c259ddb7`.
  Device export 2026-12-16 15:28:22, Android SDK 37 ARM64: 1023/1023,
  925 ms normal probe, 12/12 stress cycles in 20637 ms, thermal status 0.
  Previous watchdog test at 24483bf; no claim of arbitrary native-hang coverage.
- Frozen-output gate: `744abe8312df596e1be7141d393b53c4e12600ef`.
  DEV #2494, TEST #2571 and Native Security #40 passed
  (runs 49754259919, 49754260155, 49754259775).
- Native source pin `04be246001599f5995fa2f2d8c91a0f198d3f34c`;
  wrapper `673a6df92081f53adfb45567d8f38de310ca097a`.
  Reviewed patch_engine.py, patch_jni.py, build.sh, packaging and
  provenance-review policy. Existing exact artifact pins remain unchanged.

## Upstream reconciliation

GitHub compare API checked on 2026-12-16. The following fixes are ancestors
of the pinned engine (behind_by=0 when comparing fix...pin):
- CVE-2025-69653: 1dbba8a88eaa40d15a8a9b70bb1a0b8fb5b552e6.
  https://nvd.nist.gov/vuln/detail/CVE-2025-69653
- CVE-2025-69654: fcd33c1afa7b3028531f53cd1190a3877454f6b3.
  https://osv.dev/vulnerability/CVE-2025-69654
- CVE-2025-12745: c6fe5a98fd3ef3b7064e6e0145dfebfe12449fea.
  https://nvd.nist.gov/vuln/detail/CVE-2025-12745

CVE-2026-88378 explicitly concerns the pinned revision. The local overlay
range-checks the narrowing operation and denies binary object loading.
This is mitigation in the diagnostic build, not certification of arbitrary
source execution. https://osv.dev/vulnerability/CVE-2026-88378

Upstream issue #546 reports native operations that may exceed interpreter
interruption budgets on the pinned revision. The isolated process watchdog
is defense in depth, not a repair of all such operations.
https://github.com/bellard/quickjs/issues/546

Newer upstream issue #610 (2026-11-09) reports source-language security and
correctness issues in a newer tree. Its AI-assisted report is not independent
certification of Capsule. The exact pinned tree has neither intl/ nor
temporal/, so findings limited to those implementations must not be
automatically assigned to this build. The report also discusses core-engine
issues that require separate applicability review. In particular, upstream
commit a6da4a30d3db00094781d963c8248e3ee3a6726c (lexical scope limit, 2026-11-23)
is a descendant of the pin, not included in it. Applicability to Capsule's
bounded source input has not been independently demonstrated.
https://github.com/bellard/quickjs/issues/610
https://github.com/bellard/quickjs/commit/a6da4a30d3db00094781d963c8248e3ee3a6726c

Observed upstream master: 6daaa0f12ac4614ffe81376f6f86cc962d4693e7,
174 commits ahead of the pinned engine, zero behind. Do not silently adopt
master; the wrapper ABI, overlay anchors, source graph and runtime behavior
must be reviewed against a specific replacement revision.

## Gate matrix

| Condition | Result | Limit |
|---|---|---|
| Pinned source graph and bundled notices | CI verified | Not publisher identity |
| Matching wrapper/compiler dependency hashes | CI verified | Observed pins, not full bootstrap trust |
| Frozen native/JAR/AAR hashes | CI verified | Reproducibility in observed runners |
| ELF protections, JNI symbols, final DEX ABI | CI verified | Not memory-safety proof |
| Experimental service and native inventory | CI verified for DEV/TEST | Does not certify every release artifact |
| Local diagnostic and repeated lifecycle | Device verified at 47aba21 | Fixed inputs only |
| Resource ceilings and interruption | Bounded tests passed | Native allocations and operations outside engine accounting remain |
| Independent native/JNI review | OPEN | No independent reviewer sign-off |
| Current upstream fixes and applicability | OPEN | Newer core fixes require reconciliation |
| Publisher/bootstrap/toolchain trust | OPEN | Existing signature collector explicitly records unverified evidence |
| External-input admission | CLOSED | No scripts, bytecode, resolver data, credentials or network |

## Ordered next work (separate candidate, preserve the frozen baseline)

1. Review upstream changes since the exact pin, classify core fixes versus
   unavailable features/CLI, and select a specific compatible engine revision.
   Do not import exploit examples or add any external-input execution path.
2. On a separately reviewed source-only candidate, rebase the native overlay
   against that revision, preserving binary-object denial, no host/module
   bindings, resource ceilings, lifecycle ownership and isolated worker.
   Keep the present baseline hashes intact until replacement outputs have
   been independently assessed.
3. Obtain independent review of native/JNI memory safety, error unwinding,
   thread ownership, compiler/runtime artifact trust and the process boundary.
   Document findings and reviewer identity/evidence separately. Existing
   checksums and the Maven signature packet collector do not meet this bar.
4. After candidate review, verify the same bounded local fixtures, independent
   watchdog and reproducible output. No new diagnostic catalogue is required
   merely to accumulate passing runs.
5. Reconsider scope only after the actual security gates are satisfied.
   Until then do not alter the playback resolver, access controls,
   authentication, transport behavior or production engine selection.

No runtime changes in this review. No security gate waived.
