import importlib.util
import os
import struct
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("audit", Path(__file__).parents[1] / "audit-apk-abis.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


def fixture_elf(abi, *, alignments=(0x4000, 0x10000), mutation=None):
    elf_class, machine = module.ARCHITECTURES[abi]
    size = 20 if elf_class == 1 else 64 + 56 * len(alignments)
    data = bytearray(size)
    data[:7] = b"\x7fELF" + bytes([elf_class, 1, 1])
    struct.pack_into("<HHI" if elf_class == 2 else "<HH", data, 16, *((3, machine, 1) if elf_class == 2 else (3, machine)))
    if elf_class == 1:
        return bytes(data)
    struct.pack_into("<Q", data, 32, 64)
    struct.pack_into("<HHH", data, 52, 64, 56, len(alignments))
    for index, alignment in enumerate(alignments):
        struct.pack_into("<IIQQQQQQ", data, 64 + index * 56, 1, 5, 0, 0x10000 * index, 0, size, size, alignment)
    if mutation == "incongruent":
        struct.pack_into("<Q", data, 64 + 16, 0x1000)
    elif mutation == "no_load":
        for index in range(len(alignments)):
            struct.pack_into("<I", data, 64 + index * 56, 2)
    elif mutation == "bad_phentsize":
        struct.pack_into("<H", data, 54, 48)
    elif mutation == "truncated":
        return bytes(data[:-5])
    return bytes(data)


class ApkAbiAuditTest(unittest.TestCase):
    def fixture(self, root, abis, *, wrong=False, missing=False, overrides=None, compression=zipfile.ZIP_DEFLATED):
        path = Path(root) / "test.apk"
        overrides = overrides or {}
        with zipfile.ZipFile(path, "w", compression=compression) as apk:
            for abi in abis:
                for library in sorted(module.LIBRARIES):
                    if missing and library == "libjnidispatch.so":
                        continue
                    data = bytearray(overrides.get((abi, library), fixture_elf(abi)))
                    if wrong:
                        data[4] = 2 if data[4] == 1 else 1
                    apk.writestr(f"lib/{abi}/{library}", data)
        return path

    def test_each_variant(self):
        with tempfile.TemporaryDirectory() as root:
            for variant in [*module.ARCHITECTURES, "universal"]:
                abis = module.ARCHITECTURES if variant == "universal" else [variant]
                result = module.audit(self.fixture(root, abis), variant)
                self.assertEqual(variant, result["variant"])

    def test_rejects_wrong_elf_missing_jna_and_extra_abi(self):
        with tempfile.TemporaryDirectory() as root:
            for wrong, missing, abis in [(True, False, ["armeabi-v7a"]),
                                         (False, True, ["armeabi-v7a"]),
                                         (False, False, module.ARCHITECTURES)]:
                with self.assertRaises(ValueError):
                    module.audit(self.fixture(root, abis, wrong=wrong, missing=missing), "armeabi-v7a")

    def test_rejects_any_four_kib_load_even_in_compressed_jni(self):
        with tempfile.TemporaryDirectory() as root:
            for abi in ("arm64-v8a", "x86_64"):
                for library in sorted(module.LIBRARIES):
                    with self.subTest(abi=abi, library=library):
                        path = self.fixture(root, [abi], overrides={(abi, library): fixture_elf(abi, alignments=(0x4000, 0x1000))})
                        with self.assertRaisesRegex(ValueError, rf"lib/{abi}/{library}.*0x1000"):
                            module.audit(path, abi)

    def test_rejects_invalid_or_missing_program_headers(self):
        with tempfile.TemporaryDirectory() as root:
            abi = "arm64-v8a"
            for mutation in ("incongruent", "no_load", "bad_phentsize", "truncated"):
                with self.subTest(mutation=mutation):
                    path = self.fixture(root, [abi], overrides={(abi, "libtgwsproxy.so"): fixture_elf(abi, mutation=mutation)})
                    with self.assertRaises(ValueError):
                        module.audit(path, abi)

    def test_accepts_stored_elf_at_elf_layer_but_requires_external_apk_gate(self):
        with tempfile.TemporaryDirectory() as root:
            path = self.fixture(root, ["arm64-v8a"], compression=zipfile.ZIP_STORED)
            self.assertEqual("arm64-v8a", module.audit(path, "arm64-v8a")["variant"])
            align = Path(root) / "zipalign"
            align.touch()
            with patch.object(module.subprocess, "run") as completed:
                completed.return_value = subprocess.CompletedProcess(args=[], returncode=1, stdout="17 lib/test.so (BAD)\nVerification FAILED\n")
                with self.assertRaisesRegex(ValueError, "zipalign.*16 KiB"):
                    module.verify_zip_alignment(path, align)
            with patch.object(module.subprocess, "run") as completed:
                completed.return_value = subprocess.CompletedProcess(args=[], returncode=0, stdout="Verification successful\n")
                module.verify_zip_alignment(path, align)
            self.assertEqual([str(align.resolve()), "-c", "-P", "16", "-v", "4", str(path.resolve())],
                             completed.call_args.args[0])

    def test_finds_build_tools_35_or_newer_numerically_and_ignores_preview(self):
        with tempfile.TemporaryDirectory() as root:
            build_tools = Path(root) / "build-tools"
            binary = "zipalign.exe" if os.name == "nt" else "zipalign"
            paths = {}
            for version in ("34.0.1", "35.0.2", "35.0.10", "36.0.0-rc1"):
                exe = build_tools / version / binary
                exe.parent.mkdir(parents=True)
                exe.touch()
                paths[version] = exe
            with patch.dict(os.environ, {"ANDROID_SDK_ROOT": root, "ANDROID_HOME": ""}):
                self.assertEqual(paths["35.0.10"], module.find_sdk_zipalign())
                paths["35.0.2"].unlink()
                paths["35.0.10"].unlink()
                with self.assertRaisesRegex(ValueError, r"35\.0\.0"):
                    module.find_sdk_zipalign()


if __name__ == "__main__":
    unittest.main()
