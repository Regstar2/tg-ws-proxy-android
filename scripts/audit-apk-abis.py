"""Fail closed on missing, mislabeled or 16 KiB-incompatible APK native libraries."""
import argparse
import hashlib
import json
import os
import re
import struct
import subprocess
import zipfile
from pathlib import Path

ARCHITECTURES = {
    "armeabi-v7a": (1, 40),
    "arm64-v8a": (2, 183),
    "x86": (1, 3),
    "x86_64": (2, 62),
}
LIBRARIES = {"libtgwsproxy.so", "libjnidispatch.so"}
PAGE_SIZE = 16 * 1024
PT_LOAD = 1
ELF64_HEADER_SIZE = 64
ELF64_PROGRAM_HEADER = struct.Struct("<IIQQQQQQ")
MIN_BUILD_TOOLS = (35, 0, 0)


def elf64_load_alignments(data, name):
    if len(data) < ELF64_HEADER_SIZE:
        raise ValueError(f"{name}: truncated ELF64 header")
    phoff, = struct.unpack_from("<Q", data, 32)
    ehsize, phentsize, phnum = struct.unpack_from("<HHH", data, 52)
    if (ehsize != ELF64_HEADER_SIZE or phoff < ehsize or phnum in (0, 0xffff) or
            phentsize != ELF64_PROGRAM_HEADER.size or phoff + phentsize * phnum > len(data)):
        raise ValueError(f"{name}: invalid ELF64 program header table")

    alignments = []
    for index in range(phnum):
        ptype, _, offset, vaddr, _, filesz, memsz, alignment = ELF64_PROGRAM_HEADER.unpack_from(
            data, phoff + index * phentsize,
        )
        if ptype != PT_LOAD:
            continue
        if alignment < PAGE_SIZE or alignment & (alignment - 1):
            raise ValueError(f"{name}: PT_LOAD[{index}] alignment {alignment:#x} is not valid for 16 KiB")
        if (vaddr - offset) % alignment:
            raise ValueError(f"{name}: PT_LOAD[{index}] file offset and virtual address are not congruent")
        if filesz > memsz or offset + filesz > len(data):
            raise ValueError(f"{name}: PT_LOAD[{index}] file range is invalid")
        alignments.append(f"{alignment:#x}")

    if not alignments:
        raise ValueError(f"{name}: no ELF64 PT_LOAD segments")
    return alignments


def find_sdk_zipalign():
    sdk = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    sdk_root = Path(sdk) if sdk else (Path(r"C:\Android\SDK") if os.name == "nt" else None)
    if sdk_root is not None:
        build_tools = sdk_root / "build-tools"
        executable = "zipalign.exe" if os.name == "nt" else "zipalign"
        candidates = []
        if build_tools.is_dir():
            for directory in build_tools.iterdir():
                if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", directory.name):
                    continue
                version = tuple(map(int, directory.name.split(".")))
                binary = directory / executable
                if version >= MIN_BUILD_TOOLS and binary.is_file():
                    candidates.append((version, binary))
        if candidates:
            return max(candidates)[1]
    raise ValueError("zipalign needs Android SDK Build Tools 35.0.0 or newer; set ANDROID_SDK_ROOT or --zipalign")


def verify_zip_alignment(path, zipalign):
    zipalign = Path(zipalign).resolve()
    if not zipalign.is_file():
        raise ValueError(f"zipalign executable not found: {zipalign}")
    command = [str(zipalign), "-c", "-P", "16", "-v", "4", str(Path(path).resolve())]
    try:
        result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                encoding="utf-8", errors="replace", timeout=60, check=False)
    except subprocess.TimeoutExpired as error:
        raise ValueError("zipalign 16 KiB verification timed out") from error
    if result.returncode:
        lines = result.stdout.splitlines()
        failures = [line for line in lines if "(BAD" in line or "Verification FAILED" in line]
        details = "\n".join(failures or lines[-12:])
        raise ValueError(f"zipalign 16 KiB verification failed (exit {result.returncode}):\n{details}")


def audit(path, variant):
    expected = set(ARCHITECTURES) if variant == "universal" else {variant}
    alignments = {}
    with zipfile.ZipFile(path) as apk:
        names = apk.namelist()
        if len(names) != len(set(names)):
            raise ValueError("Duplicate ZIP entries")
        native = {name for name in names if name.startswith("lib/") and name.endswith(".so")}
        wanted = {f"lib/{abi}/{lib}" for abi in expected for lib in LIBRARIES}
        if native != wanted:
            raise ValueError(f"Unexpected native payload: missing={wanted-native}, extra={native-wanted}")
        for name in sorted(native):
            data = apk.read(name)
            header = data[:20]
            abi = name.split("/")[1]
            elf_class, machine = ARCHITECTURES[abi]
            if (len(header) != 20 or header[:4] != b"\x7fELF" or
                    header[4] != elf_class or header[5] != 1 or
                    struct.unpack_from("<HH", header, 16) != (3, machine)):
                raise ValueError(f"Wrong ELF class/machine/type: {name}")
            if elf_class == 2:
                alignments[name] = elf64_load_alignments(data, name)
        forbidden = (".jks", ".keystore", ".pem", ".key", ".env")
        if any(name.lower().endswith(forbidden) for name in names):
            raise ValueError("Sensitive file extension in APK")
    path = Path(path)
    return {"path": str(path.resolve()), "variant": variant, "size": path.stat().st_size,
            "sha256": hashlib.sha256(path.read_bytes()).hexdigest(), "libraries": sorted(native),
            "elf64_load_alignments": alignments}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("variant", choices=[*ARCHITECTURES, "universal"])
    parser.add_argument("--check-zipalign", action="store_true", help="verify ZIP layout with the Android SDK zipalign")
    parser.add_argument("--zipalign", type=Path, help="override the SDK zipalign executable and verify ZIP layout")
    args = parser.parse_args()
    try:
        report = audit(args.apk, args.variant)
        if args.check_zipalign or args.zipalign is not None:
            verify_zip_alignment(args.apk, args.zipalign or find_sdk_zipalign())
            report["zipalign_page_kib"] = 16
    except (OSError, ValueError, zipfile.BadZipFile) as error:
        parser.exit(1, f"APK audit failed: {error}\n")
    print(json.dumps(report, indent=2))
