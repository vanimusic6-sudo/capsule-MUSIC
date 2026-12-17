#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
umask 077
export LC_ALL=C
export GIT_CONFIG_NOSYSTEM=1
export GIT_CONFIG_GLOBAL=/dev/null
export GIT_TERMINAL_PROMPT=0
export GIT_NO_REPLACE_OBJECTS=1

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# Fail before SDK checks, network fetches or native compilation if a local
# Python overlay or packaging script cannot even be parsed. No bytecode files.
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys

root = Path(sys.argv[1])
for name in ("patch_engine.py", "patch_jni.py", "package_candidate.py", "test_package_candidate.py"):
    path = root / name
    compile(path.read_bytes(), str(path), "exec")
print("Local QuickJS build scripts: syntax PASS")
PY
: "${ANDROID_NDK_HOME:?Set the pinned Android NDK path}"
# Check the installed revision, not just the directory name supplied by CI.
NDK_REVISION=29.0.14206865
if ! awk -F= -v expected="$NDK_REVISION" '
    $1 ~ /^[[:space:]]*Pkg[.]Revision[[:space:]]*$/ {
      count++
      version=$2
      gsub(/^[[:space:]]+|[[:space:]]+$/, "", version)
      if (NF != 2 || version != expected) invalid=1
    }
    END { exit !(count == 1 && !invalid) }
  ' "$ANDROID_NDK_HOME/source.properties"; then
  echo 'Unexpected or missing Android NDK revision; manual review required' >&2
  exit 1
fi
printf 'Verified Android NDK revision: %s\n' "$NDK_REVISION"
WRAPPER=673a6df92081f53adfb45567d8f38de310ca097a
WRAPPER_ENGINE=04be246001599f5995fa2f2d8c91a0f198d3f34c
ENGINE="$WRAPPER_ENGINE"
VECTOR=774773d4cb1e66dd736e90e7f482d4f22af464c6
# Fixed review-only qualification. Optional wrapper compilation produces
# evidence only, never a Maven artifact or an APK.
REVIEW_CANDIDATE=0
if [[ "${1:-}" == --review-candidate ]]; then
  [[ "$#" -eq 2 || "$#" -eq 3 ]]
  shift
  REVIEW_CANDIDATE=1
  ENGINE=6daaa0f12ac4614ffe81376f6f86cc962d4693e7
fi
test "$#" -eq 1 || test "$#" -eq 2
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
# Normalize the actual temporary directory path used by CMake.
WORK="$(cd "$WORK" && pwd -P)"
OUT="${1:?Output directory required}"
mkdir -p "$OUT"
OUT="$(cd "$OUT" && pwd)"
# Refuse stale output: a failed build must not leave a previous library looking current.
test -z "$(ls -A "$OUT")"

checkout_exact() {
  local url="$1" sha="$2" dest="$3"
  mkdir -p "$dest"
  # Do not inherit templates/hooks from the runner. Validate fetched Git
  # objects before checkout and reject protocols other than HTTPS.
  git -C "$dest" init -q --template=
  git -C "$dest" -c protocol.allow=never -c protocol.https.allow=always \
    -c fetch.fsckObjects=true -c transfer.fsckObjects=true \
    -c http.sslVerify=true -c http.followRedirects=false \
    fetch --no-tags --depth=1 "$url" "$sha"
  test "$(git -C "$dest" rev-parse FETCH_HEAD)" = "$sha"
  git -C "$dest" fsck --strict --no-reflogs
  git -C "$dest" -c core.hooksPath=/dev/null checkout -q --detach FETCH_HEAD
  test "$(git -C "$dest" rev-parse HEAD)" = "$sha"
}

checkout_exact https://github.com/dokar3/quickjs-kt.git "$WRAPPER" "$WORK/wrapper"
test "$(git -C "$WORK/wrapper" ls-tree HEAD quickjs/native/quickjs | awk '{print $3}')" = "$WRAPPER_ENGINE"
test "$(git -C "$WORK/wrapper" ls-tree HEAD quickjs/native/c-vector | awk '{print $3}')" = "$VECTOR"
NATIVE="$WORK/wrapper/quickjs/native"
checkout_exact https://github.com/bellard/quickjs.git "$ENGINE" "$NATIVE/quickjs"
checkout_exact https://github.com/eteran/c-vector.git "$VECTOR" "$NATIVE/c-vector"
QJS="$NATIVE/quickjs"
# Verify the notices shipped in the APK against the exact pinned upstream
# license files before any upstream build code runs.
LICENSE_DIR="$ROOT/../../app/src/main/assets/third_party/quickjs"
check_license() {
  local source="$1" shipped="$2"
  if ! cmp -s -- "$source" "$LICENSE_DIR/$shipped"; then
    printf 'Missing or mismatched bundled license: %s\n' "$shipped" >&2
    exit 1
  fi
}
check_license "$WORK/wrapper/LICENSE.txt" quickjs-kt-APACHE-2.0.txt
check_license "$QJS/LICENSE" quickjs-MIT.txt
check_license "$NATIVE/c-vector/LICENSE" c-vector-MIT.txt
echo 'Pinned upstream licenses match bundled notices'
python3 "$ROOT/patch_engine.py" "$QJS/quickjs.c"
if [[ "$REVIEW_CANDIDATE" -eq 1 ]]; then
  # Deliberately exclude the new experimental Intl/Temporal surface.
  # Enforce at the translation unit rather than trusting CMake defaults.
  python3 - "$QJS/quickjs.c" <<'PY'
from pathlib import Path
import sys
path = Path(sys.argv[1])
source = path.read_text(encoding="utf-8")
guard = "#ifdef CONFIG_TEMPORAL_INTL\n#error Candidate must exclude Intl and Temporal\n#endif\n"
path.write_text(guard + source, encoding="utf-8")
PY
fi
git -C "$QJS" diff --check
test "$(git -C "$QJS" diff --name-only)" = quickjs.c
git -C "$QJS" diff -- quickjs.c > "$OUT/engine.patch"
python3 "$ROOT/patch_jni.py" "$NATIVE"
WRAPPER_KOTLIN=quickjs/src/jniMain/kotlin/com/dokar/quickjs/QuickJs.jni.kt
WRAPPER_COMMON=quickjs/native/common
git -C "$WORK/wrapper" diff --check -- quickjs/native/jni "$WRAPPER_COMMON" "$WRAPPER_KOTLIN"
test "$(git -C "$WORK/wrapper" diff --name-only -- quickjs/native/jni "$WRAPPER_COMMON" "$WRAPPER_KOTLIN")" = "$(printf '%s\n' "$WRAPPER_COMMON/quickjs_interrupt.c" "$WRAPPER_COMMON/quickjs_interrupt.h" quickjs/native/jni/exception_util.c quickjs/native/jni/jni_globals_generated.c quickjs/native/jni/jni_string_util.c quickjs/native/jni/module_loader.c quickjs/native/jni/quickjs_jni.c "$WRAPPER_KOTLIN")"
git -C "$WORK/wrapper" diff -- quickjs/native/jni "$WRAPPER_COMMON" "$WRAPPER_KOTLIN" > "$OUT/jni.patch"

# Preserve upstream attribution and exact source identities.
cp "$WORK/wrapper/LICENSE.txt" "$OUT/quickjs-kt-APACHE-2.0.txt"
cp "$QJS/LICENSE" "$OUT/quickjs-MIT.txt"
cp "$NATIVE/c-vector/LICENSE" "$OUT/c-vector-MIT.txt"
printf 'wrapper=%s\nengine=%s\nc-vector=%s\n' "$WRAPPER" "$ENGINE" "$VECTOR" > "$OUT/source-revisions.txt"
if [[ "$REVIEW_CANDIDATE" -eq 1 ]]; then
  printf '%s\n' 'UNAPPROVED_NATIVE_ONLY' 'CONFIG_TEMPORAL_INTL=disabled' "wrapper-gitlink=$WRAPPER_ENGINE" "candidate-engine=$ENGINE" > "$OUT/REVIEW_ONLY.txt"
fi
cp "$ANDROID_NDK_HOME/source.properties" "$OUT/ndk-source.properties"

# Independent host checks: exercise the patched reader on benign bytecode,
# then prove the source-only build rejects that same locally generated bytecode.
VERSION="$(tr -d '\r\n' < "$QJS/VERSION")"
for policy in reader source-only; do
  defs=()
  if [[ "$policy" == source-only ]]; then defs+=(-DCAPSULE_SOURCE_ONLY=1); fi
  clang -O1 -g -fno-omit-frame-pointer -fsanitize=address,undefined \
    -fno-sanitize-recover=all -D_GNU_SOURCE -DCONFIG_VERSION="\"$VERSION\"" \
    -DCONFIG_BIGNUM "${defs[@]}" -I"$QJS" \
    -I"$NATIVE/common" "$ROOT/synthetic_test.c" "$NATIVE/common/quickjs_interrupt.c" \
    "$QJS/quickjs.c" "$QJS/cutils.c" \
    "$QJS/dtoa.c" "$QJS/libregexp.c" "$QJS/libunicode.c" \
    -lm -ldl -lpthread -o "$WORK/test-$policy"
  ASAN_OPTIONS=detect_leaks=1:halt_on_error=1 UBSAN_OPTIONS=halt_on_error=1 \
    timeout 60s "$WORK/test-$policy" | tee "$OUT/sanitizer-$policy.txt"
done

# Bounded coverage-guided parser fuzzing. Only mutate bundled synthetic seeds.
# Compile-only: generated programs are never evaluated or deserialized.
mkdir "$WORK/corpus"
printf '%s\n' 'const x = [1,2,3]; x.map(n => n + 1)' > "$WORK/corpus/array.js"
printf '%s\n' 'const greeting = `hello ${1+2}`;' > "$WORK/corpus/template.js"
printf '%s\n' 'function f(x) { return {value:x}; }' > "$WORK/corpus/function.js"
printf '%s\n' 'let x = /abc/u; const y = "text";' > "$WORK/corpus/regexp.js"
clang -O1 -g -fno-omit-frame-pointer -fsanitize=fuzzer,address,undefined \
  -fno-sanitize-recover=all -D_GNU_SOURCE -DCONFIG_VERSION="\"$VERSION\"" \
  -DCONFIG_BIGNUM -DCAPSULE_SOURCE_ONLY=1 -I"$QJS" \
  "$ROOT/parser_fuzz.c" "$QJS/quickjs.c" "$QJS/cutils.c" \
  "$QJS/dtoa.c" "$QJS/libregexp.c" "$QJS/libunicode.c" \
  -lm -ldl -lpthread -o "$WORK/parser-fuzz"
ASAN_OPTIONS=detect_leaks=1:halt_on_error=1 UBSAN_OPTIONS=halt_on_error=1 \
  timeout 90s "$WORK/parser-fuzz" -seed=42817 -runs=2000 -max_len=1024 \
    -timeout=5 -rss_limit_mb=1024 -print_final_stats=1 \
    -artifact_prefix="$WORK/" "$WORK/corpus" 2>&1 | tee "$OUT/parser-fuzz.txt"
echo "Bounded compile-only parser fuzz: PASS" | tee -a "$OUT/parser-fuzz.txt"

# No Gradle plugin or publication script from the upstream repository is run.
# Random checkout paths can enter __FILE__ strings or debug information and
# affect the linker build ID. Normalize that input without removing symbols
# or disabling any of the binary hardening checks.
cmake -S "$NATIVE" -B "$WORK/android" -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 \
  -DTARGET_PLATFORM=android -DLIBRARY_TYPE=shared -DBUILD_WITH_JNI=ON \
  -DCMAKE_BUILD_TYPE=MinSizeRel \
  -DCMAKE_C_FLAGS="-DCAPSULE_SOURCE_ONLY=1 -fstack-protector-strong -D_FORTIFY_SOURCE=2 -fvisibility=hidden \"-ffile-prefix-map=$WORK=/capsule/quickjs-build\"" \
  -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,relro,-z,now"
cmake --build "$WORK/android" --parallel 2
LIB="$WORK/android/libquickjs.so"
test -s "$LIB"
# Keep upstream JNI names; reject a missing bridge or wrong architecture.
READELF="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
# With pipefail, grep -q can close the pipe before llvm-readelf finishes
# writing, turning a successful ELF inspection into an I/O error (exit 74).
# Capture complete reports first, then test them without a producer pipe.
check_report() {
  local pattern="$1" report="$2" description="$3"
  if ! grep -Eq "$pattern" "$report"; then
    printf 'ELF validation failed: %s\n' "$description" >&2
    exit 1
  fi
  printf 'ELF validation passed: %s\n' "$description"
}
echo 'Inspecting ARM64 ELF header'
"$READELF" -h "$LIB" > "$OUT/elf-header.txt"
check_report 'Machine:[[:space:]]+AArch64' "$OUT/elf-header.txt" 'AArch64 machine'
echo 'Inspecting JNI bridge symbols'
"$READELF" --dyn-syms --wide "$LIB" > "$OUT/jni-symbols.txt"
python3 "$ROOT/package_candidate.py" verify-jni-symbols "$OUT/jni-symbols.txt"
echo 'Inspecting ELF program headers'
"$READELF" -lW "$LIB" > "$OUT/elf-program-headers.txt"
check_report 'GNU_RELRO' "$OUT/elf-program-headers.txt" 'GNU_RELRO'
# Require actual binary protections, not merely compiler/linker options.
check_report '^[[:space:]]*GNU_STACK[[:space:]].*[[:space:]]R[[:space:]]*W[[:space:]]+0x[[:xdigit:]]+[[:space:]]*$' "$OUT/elf-program-headers.txt" 'non-executable stack'
"$READELF" -dW "$LIB" >> "$OUT/elf-program-headers.txt"
check_report '\(FLAGS\).*BIND_NOW|\(FLAGS_1\).*[[:space:]]NOW([[:space:]]|$)' "$OUT/elf-program-headers.txt" 'immediate binding (full RELRO)'
if grep -Eq '(^|[^[:alnum:]_])TEXTREL([^[:alnum:]_]|$)' "$OUT/elf-program-headers.txt"; then
  echo 'ELF validation failed: text relocations' >&2
  exit 1
fi
echo 'ELF validation passed: no text relocations'
# Independently inspect the actual binary before accepting it as a candidate.
python3 "$ROOT/package_candidate.py" verify-elf "$LIB"
cp "$LIB" "$OUT/libquickjs.so"
(cd "$OUT" && sha256sum engine.patch jni.patch libquickjs.so source-revisions.txt ndk-source.properties \
    quickjs-kt-APACHE-2.0.txt quickjs-MIT.txt c-vector-MIT.txt \
    sanitizer-reader.txt sanitizer-source-only.txt elf-header.txt jni-symbols.txt \
    elf-program-headers.txt parser-fuzz.txt > SHA256SUMS && sha256sum -c SHA256SUMS)

# The qualification build is deliberately ineligible for APK packaging.
# The existing package_candidate.py also rejects the changed source revision.
if [[ "$REVIEW_CANDIDATE" -eq 1 ]]; then
  (cd "$OUT" && sha256sum REVIEW_ONLY.txt >> SHA256SUMS && sha256sum -c SHA256SUMS)
  echo 'Native-only candidate built; NOT approved for APK packaging or external input'
  if [[ "$#" -eq 1 ]]; then
    exit 0
  fi
fi

# APK jobs additionally compile the pinned Kotlin wrapper from the same checkout.
# Native-only CI continues to produce the existing independent evidence bundle.
if [[ $# -eq 2 ]]; then
  WRAPPER_OUT="$2"
  mkdir -p "$WRAPPER_OUT"
  WRAPPER_OUT="$(cd "$WRAPPER_OUT" && pwd -P)"
  test -z "$(ls -A "$WRAPPER_OUT")"
  # The pinned plugin has occasionally failed to resolve on one hosted runner
  # while the identical parallel APK job succeeded. Retry that exact failure
  # only, preserving all repository restrictions and checksum verification.
  # Compiler errors, checksum mismatches and other failures remain fatal.
  for attempt in 1 2 3; do
    wrapper_log="$WORK/wrapper-gradle-attempt-$attempt.log"
    if gradle -p "$ROOT/wrapper-gradle" --project-cache-dir "$WORK/wrapper-gradle-cache" \
      -PquickjsReviewedSource="$WORK/wrapper/quickjs" \
      -PquickjsWrapperOutput="$WRAPPER_OUT" \
      jvmJar --no-daemon --no-build-cache --rerun-tasks --max-workers=2 --stacktrace \
      2>&1 | tee "$wrapper_log"; then
      break
    else
      status=$?
      if [[ "$attempt" -eq 3 ]] || ! grep -Fq "could not resolve plugin artifact 'org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21'" "$wrapper_log"; then
        exit "$status"
      fi
      # UnknownPluginException occurs during configuration, before wrapper
      # outputs are generated. Refuse to reuse any partial wrapper evidence.
      test -z "$(ls -A "$WRAPPER_OUT")"
      printf 'Pinned Kotlin plugin resolution failed; retry %s/3 after backoff\n' "$((attempt + 1))"
      sleep "$((attempt * 10))"
    fi
  done
  test -s "$WRAPPER_OUT/classes.jar"
  test -s "$WRAPPER_OUT/compile-classpath.txt"
  test -s "$WRAPPER_OUT/compile-classpath-all.txt"
  test -s "$WRAPPER_OUT/compiler-classpath.txt"
  cp "$WORK/wrapper/quickjs/consumer-rules.pro" "$WRAPPER_OUT/proguard.txt"
  cp "$OUT/source-revisions.txt" "$WRAPPER_OUT/source-revisions.txt"
  (cd "$WRAPPER_OUT" && sha256sum classes.jar proguard.txt source-revisions.txt compile-classpath.txt compile-classpath-all.txt compiler-classpath.txt > SHA256SUMS)
  echo 'Compiled Android Kotlin wrapper from pinned source (no published Android AAR)'
  if [[ "$REVIEW_CANDIDATE" -eq 1 ]]; then
    # The Kotlin sources and compiler were not changed for the new engine.
    # Independently compare their actual compiled bytes and exact inventories.
    # Never auto-learn a digest or create a candidate Maven repository.
    python3 - "$ROOT" "$WRAPPER_OUT" <<'PY'
import sys
from pathlib import Path
sys.path.insert(0, sys.argv[1])
import package_candidate as p
root = Path(sys.argv[2])
classes = p.bounded_file(root / "classes.jar", p.LIMIT)
p.require(p.sha(classes) == p.REVIEWED_OUTPUT_SHA256["classes.jar"],
          "Review wrapper JAR differs from device-tested baseline")
p.require(p.bounded_file(root / "compile-classpath.txt", 65536)
          == p.EXPECTED_WRAPPER_COMPILE_CLASSPATH,
          "Review wrapper compile pins differ")
p.verify_compile_inventory(p.bounded_file(root / "compile-classpath-all.txt", 65536))
p.verify_compiler_inventory(p.bounded_file(root / "compiler-classpath.txt", 65536))
print("Candidate wrapper JAR matches device-tested baseline: " + p.sha(classes))
PY
    printf '%s\n' 'UNAPPROVED_WRAPPER_EVIDENCE_ONLY' > "$WRAPPER_OUT/REVIEW_ONLY.txt"
    (cd "$WRAPPER_OUT" && sha256sum REVIEW_ONLY.txt >> SHA256SUMS && sha256sum -c SHA256SUMS)
  fi
fi

# Run the patched JNI bridge in a separate Linux JVM. This artifact must
# never enter either Android evidence directory or the APK repository.
if [[ -n "${CAPSULE_HOST_JNI_OUT:-}" ]]; then
  [[ "$REVIEW_CANDIDATE" -eq 1 && "$#" -eq 2 && "$(uname -sm)" == "Linux x86_64" ]]
  test -f "$JAVA_HOME/include/linux/jni_md.h"
  mkdir -p "$(dirname "$CAPSULE_HOST_JNI_OUT")"
  mkdir "$CAPSULE_HOST_JNI_OUT"
  # Neutral platform uses the same CMake source list without a Zig cross toolchain.
  cmake -S "$NATIVE" -B "$WORK/host" -G Ninja \
    -DTARGET_PLATFORM=capsule_host -DLIBRARY_TYPE=shared -DBUILD_WITH_JNI=ON \
    -DCMAKE_BUILD_TYPE=MinSizeRel -DCMAKE_C_COMPILER=clang \
    -DCMAKE_C_FLAGS="-DCAPSULE_SOURCE_ONLY=1 -D_GNU_SOURCE -fstack-protector-strong -fvisibility=hidden -I$JAVA_HOME/include -I$JAVA_HOME/include/linux" \
    -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,relro,-z,now,-z,defs -lm -lpthread -ldl -Wl,--no-as-needed -lm"
  cmake --build "$WORK/host" --parallel 2
  install -m 0500 "$WORK/host/libquickjs.so" "$CAPSULE_HOST_JNI_OUT/libquickjs.so"
  install -m 0400 "$WRAPPER_OUT/classes.jar" "$CAPSULE_HOST_JNI_OUT/classes.jar"
fi
