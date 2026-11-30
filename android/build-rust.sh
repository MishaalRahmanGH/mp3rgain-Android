#!/usr/bin/env bash
set -euo pipefail

# Builds the Rust JNI shared library (libmp3rgui_android.so) for both
# ARM64 (arm64-v8a) and x86-64 (x86_64) Googlebooks / Android desktop devices,
# with 16 KB ELF page alignment required by Android 15+ / Googlebook OS.
#
# Usage:
#   ./android/build-rust.sh [--debug | --release] [--abi arm64-v8a|x86_64|all] [--out-dir DIR]

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RUST_DIR="$SCRIPT_DIR/rust"

PROFILE="release"
ABIS="all"
OUT_DIR=""
API_LEVEL="${ANDROID_API_LEVEL:-30}"

while [[ $# -gt 0 ]]; do
    case "$1" in
        --debug) PROFILE="debug"; shift ;;
        --release) PROFILE="release"; shift ;;
        --abi) ABIS="$2"; shift 2 ;;
        --out-dir) OUT_DIR="$2"; shift 2 ;;
        *) echo "Unknown argument: $1" >&2; exit 1 ;;
    esac
done

JNILIBS_DIR="${OUT_DIR:-$SCRIPT_DIR/app/build/rustJniLibs/$PROFILE}"

detect_ndk() {
    if [[ -n "${ANDROID_NDK_HOME:-}" && -d "$ANDROID_NDK_HOME" ]]; then
        echo "$ANDROID_NDK_HOME"
        return 0
    fi
    if [[ -n "${ANDROID_NDK_ROOT:-}" && -d "$ANDROID_NDK_ROOT" ]]; then
        echo "$ANDROID_NDK_ROOT"
        return 0
    fi
    local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    if [[ -n "$sdk" && -d "$sdk/ndk" ]]; then
        local newest
        newest="$(ls -1 "$sdk/ndk" | sort -V | tail -n 1)"
        if [[ -n "$newest" && -d "$sdk/ndk/$newest" ]]; then
            echo "$sdk/ndk/$newest"
            return 0
        fi
    fi
    echo "Error: Android NDK not found. Set ANDROID_NDK_HOME or install an NDK under \$ANDROID_HOME/ndk." >&2
    return 1
}

NDK_DIR="$(detect_ndk)"

case "$(uname -s)" in
    Linux*)  HOST_TAG="linux-x86_64" ;;
    Darwin*)
        if [[ -d "$NDK_DIR/toolchains/llvm/prebuilt/darwin-arm64" ]]; then
            HOST_TAG="darwin-arm64"
        else
            HOST_TAG="darwin-x86_64"
        fi
        ;;
    MINGW*|MSYS*|CYGWIN*) HOST_TAG="windows-x86_64" ;;
    *) echo "Unsupported host OS: $(uname -s)" >&2; exit 1 ;;
esac

TOOLCHAIN_BIN="$NDK_DIR/toolchains/llvm/prebuilt/$HOST_TAG/bin"
if [[ ! -d "$TOOLCHAIN_BIN" ]]; then
    echo "Error: NDK LLVM toolchain not found at $TOOLCHAIN_BIN" >&2
    exit 1
fi

build_target() {
    local rust_target="$1"
    local android_abi="$2"
    local clang_prefix="$3"

    local linker="$TOOLCHAIN_BIN/${clang_prefix}${API_LEVEL}-clang"
    local ar="$TOOLCHAIN_BIN/llvm-ar"
    if [[ ! -x "$linker" ]]; then
        echo "Error: NDK linker not found at $linker" >&2
        exit 1
    fi

    local target_env_upper
    target_env_upper="$(echo "$rust_target" | tr '[:lower:]-' '[:upper:]_')"

    local cargo_args=(build --manifest-path "$RUST_DIR/Cargo.toml" --target "$rust_target")
    if [[ "$PROFILE" == "release" ]]; then
        cargo_args+=(--release)
    fi

    echo "==> Building $rust_target ($android_abi, $PROFILE, API $API_LEVEL, 16 KB page-aligned)..."
    env \
        "CARGO_TARGET_${target_env_upper}_LINKER=$linker" \
        "CARGO_TARGET_${target_env_upper}_AR=$ar" \
        "CC_${rust_target//-/_}=$linker" \
        "AR_${rust_target//-/_}=$ar" \
        "RUSTFLAGS=-C link-arg=-Wl,-z,max-page-size=16384 ${RUSTFLAGS:-}" \
        cargo "${cargo_args[@]}"

    local src_so="$RUST_DIR/target/$rust_target/$PROFILE/libmp3rgui_android.so"
    local dst_dir="$JNILIBS_DIR/$android_abi"
    mkdir -p "$dst_dir"
    cp "$src_so" "$dst_dir/libmp3rgui_android.so"
    echo "    Installed -> $dst_dir/libmp3rgui_android.so"
}

if [[ "$ABIS" == "all" || "$ABIS" == "arm64-v8a" ]]; then
    build_target "aarch64-linux-android" "arm64-v8a" "aarch64-linux-android"
fi
if [[ "$ABIS" == "all" || "$ABIS" == "x86_64" ]]; then
    build_target "x86_64-linux-android" "x86_64" "x86_64-linux-android"
fi

echo "==> Done building Android native libraries."
