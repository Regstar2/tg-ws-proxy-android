#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
fixture="$(mktemp -d)"
trap 'rm -rf -- "$fixture"' EXIT

project="$fixture/project"
bin="$fixture/bin"
ndk="$fixture/ndk"
toolchain="$ndk/toolchains/llvm/prebuilt/linux-aarch64/bin"
mkdir -p "$bin" "$toolchain" "$project/scripts" "$project/native/tgwsproxy"
cp "$root/scripts/build-native-android.sh" "$project/scripts/"

cat > "$bin/uname" <<'MOCK'
#!/usr/bin/env bash
printf 'aarch64\n'
MOCK
cat > "$bin/go" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
case "${1:-} ${2:-}" in
  'env GOVERSION') printf 'go1.26.2\n' ;;
  'env CGO_LDFLAGS') printf '%s\n' "${CGO_LDFLAGS:--O2 -g}" ;;
  'build -buildmode=c-shared')
    printf '%s|%s\n' "$GOARCH" "${CGO_LDFLAGS-<unset>}" >> "$BUILD_TRACE"
    while [[ "$1" != -o ]]; do shift; done
    printf 'synthetic artifact\n' > "$2"
    ;;
  *) exit 2 ;;
esac
MOCK
cat > "$toolchain/llvm-readelf" <<'MOCK'
#!/usr/bin/env bash
case "$2" in
  */armeabi-v7a/*) printf 'Class: ELF32\nMachine: ARM\n' ;;
  */arm64-v8a/*) printf 'Class: ELF64\nMachine: AArch64\n' ;;
  *) exit 2 ;;
esac
MOCK
printf '#!/usr/bin/env bash\nexit 0\n' > "$toolchain/armv7a-linux-androideabi26-clang"
cp "$toolchain/armv7a-linux-androideabi26-clang" "$toolchain/aarch64-linux-android26-clang"
chmod +x "$bin"/* "$toolchain"/*

export PATH="$bin:$PATH" ANDROID_NDK_ROOT="$ndk" ANDROID_API_LEVEL=26 TERMUX_VERSION=fixture
export BUILD_TRACE="$fixture/trace"
page_flags='-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384'

assert_trace() {
  local expected="$1"
  if [[ "$(cat "$BUILD_TRACE")" != "$expected" ]]; then
    printf 'Unexpected ABI linker flags:\n' >&2
    cat "$BUILD_TRACE" >&2
    return 1
  fi
}

unset CGO_LDFLAGS
bash "$project/scripts/build-native-android.sh" >/dev/null
assert_trace "$(printf 'arm|<unset>\narm64|-O2 -g %s' "$page_flags")"
[[ ! -v CGO_LDFLAGS ]]

: > "$BUILD_TRACE"
export CGO_LDFLAGS='-O2 -g -Wl,--gc-sections'
bash "$project/scripts/build-native-android.sh" >/dev/null
assert_trace "$(printf 'arm|%s\narm64|%s %s' "$CGO_LDFLAGS" "$CGO_LDFLAGS" "$page_flags")"
[[ "$CGO_LDFLAGS" == '-O2 -g -Wl,--gc-sections' ]]

printf 'PASS: Termux ARMv7 unchanged; ARM64 appends 16 KiB flags to default and supplied values.\n'
