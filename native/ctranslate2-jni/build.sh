#!/usr/bin/env bash
# SentencePiece-only Android build; adapted from prior Capsule build and WM Keyboard (MIT).
set -euo pipefail

SPM_TAG=v0.2.2
SPM_COMMIT=e0cce7d37b065b5140349dbe12c6bcf6192fdd78
# The tag SentencePiece's own CMake would fetch (SPM_ABSL_PROVIDER=module).
ABSL_TAG=20260526.0
ABSL_COMMIT=5650e9cf76d3be4318d5fa3af38ee483ddfd5e4a

# The submodules a CPU build compiles: ruy for every GEMM (with its cpuinfo),
# spdlog for logging.

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
# Where the library goes: its own jniLibs directory, so the Play split that
# carries it carries nothing else. F-Droid's recipe scandeletes the same path.
OUT=${CT2_OUT:-$REPO/app/build/generated/ct2/jniLibs}
NDK=${ANDROID_NDK:-${ANDROID_NDK_HOME:-}}
[ -n "$NDK" ] && [ -f "$NDK/build/cmake/android.toolchain.cmake" ] || {
    echo "Set ANDROID_NDK to an NDK install (r27 or newer)" >&2; exit 1; }
NDK=$(cd "$NDK" && pwd -P)
grep -q "Pkg.Revision = 29.0." "$NDK/source.properties" ||
    echo "warning: not NDK r29, which F-Droid builds with; output will not match the committed libraries" >&2
BIN=$(ls -d "$NDK"/toolchains/llvm/prebuilt/*/bin)
WORK=$(cd "$(mktemp -d)" && pwd -P)
trap 'rm -rf "$WORK"' EXIT

# Network fetches retry: F-Droid's builders share GitHub with everyone, and
# a busy host refusing one clone should not fail the build.
retry() {
    local n
    for n in 1 2 3 4 5; do
        "$@" && return 0
        echo "attempt $n failed, retrying in $((n * 30)) s: $*" >&2
        sleep $((n * 30))
    done
    return 1
}
fresh_clone() {  # dir, then git clone arguments
    local dir=$1; shift
    rm -rf "$dir" && git clone "$@" "$dir"
}
check_commit() {  # dir, expected commit, name
    local got
    got=$(git -C "$1" rev-parse HEAD)
    [ "$got" = "$2" ] || { echo "$3 is at $got, expected $2" >&2; exit 1; }
}

# The sources, fetched and checked once, the first time an ABI needs the
# engine: F-Droid's armeabi-v7a entry only builds the stub and fetches nothing.
SPM= MAP="-ffile-prefix-map=$WORK=build -ffile-prefix-map=$HERE=. -ffile-prefix-map=$NDK=ndk"
prepared=
prepare() {
    [ -n "$prepared" ] && return 0
    prepared=1
    SPM=${SPM_SRC:-}
    if [ -z "$SPM" ]; then
        SPM=$WORK/sentencepiece
        retry fresh_clone "$SPM" --quiet --depth 1 --branch "$SPM_TAG" https://github.com/google/sentencepiece
        retry fresh_clone "$SPM/third_party/abseil-cpp" --quiet --depth 1 --branch "$ABSL_TAG" https://github.com/abseil/abseil-cpp
    fi
    SPM=$(cd "$SPM" && pwd -P)
    check_commit "$SPM" "$SPM_COMMIT" "SentencePiece"
    check_commit "$SPM/third_party/abseil-cpp" "$ABSL_COMMIT" "abseil"

    # Every path on the build machine is mapped out of the library (__FILE__
    # in assertion messages, the NDK's libc++ headers), so two machines with
    # the same NDK build the same bytes; F-Droid's reproducible build relies
    # on it. The last matching map wins, so the build directory comes first:
    # a fresh clone sits inside it and has to map to the same name as a
    # checkout passed in.
    MAP="-ffile-prefix-map=$WORK=build -ffile-prefix-map=$SPM=sentencepiece -ffile-prefix-map=$HERE=. -ffile-prefix-map=$NDK=ndk"
}

build() {
    local abi=$1
    prepare
    local out=$WORK/build-$abi
    cmake -S "$HERE" -B "$out" -G Ninja \
        -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-24 -DANDROID_STL=c++_static \
        -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON \
        -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_POLICY_VERSION_MINIMUM=3.5 \
        -DSPM_SRC="$SPM" -DWM_PREFIX_MAP="$MAP" > "$out.log" 2>&1 \
        || { tail -40 "$out.log"; exit 1; }
    cmake --build "$out" --target capsulespm --parallel 2 >> "$out.log" 2>&1 || { tail -60 "$out.log"; exit 1; }
    local dest=$OUT/$abi
    mkdir -p "$dest"
    "$BIN/llvm-strip" --strip-unneeded -o "$dest/libcapsulespm.so" "$out/libcapsulespm.so"
    echo "$abi libcapsulespm.so: $(wc -c < "$dest/libcapsulespm.so") bytes"
}

# Capsule ships the real engine only for arm64; other ABIs keep online translation.
build arm64-v8a
