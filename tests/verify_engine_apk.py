"""Verify actual native payloads and pinned engine; no media/network needed."""
import hashlib
import io
import struct
import sys
import zipfile

EXPECTED = "64dc23fcd1838b1c085d20b4e60c63add7d8847f93348f58f28dc91ddf9a07cf"

def elf(name, data):
    if data[:5] != b"\x7fELF\x02":
        return 0
    endian = "<" if data[5] == 1 else ">"
    phoff = struct.unpack_from(endian + "Q", data, 32)[0]
    entsize, count = struct.unpack_from(endian + "HH", data, 54)
    loads = 0
    for i in range(count):
        off = phoff + entsize * i
        if struct.unpack_from(endian + "I", data, off)[0] == 1:
            alignment = struct.unpack_from(endian + "Q", data, off + 48)[0]
            assert alignment >= 16384, (name, alignment)
            loads += 1
    return loads

for path in sys.argv[1:]:
    with zipfile.ZipFile(path) as apk:
        names = apk.namelist()
        # AAPT may shorten resource paths. Match exact content, not the filename.
        pinned = [n for n in names if n.startswith("res/") and apk.getinfo(n).file_size > 1000000
                  and hashlib.sha256(apk.read(n)).hexdigest() == EXPECTED]
        assert len(pinned) == 1, (path, "missing or duplicated pinned engine", pinned)
        assert not any("libffmpeg" in n.lower() for n in names), "Legacy FFmpeg binary included"
        count = 0
        for n in names:
            if not n.startswith(("lib/arm64-v8a/", "lib/x86_64/")):
                continue
            data = apk.read(n)
            count += elf(n, data)
            if zipfile.is_zipfile(io.BytesIO(data)):
                with zipfile.ZipFile(io.BytesIO(data)) as archive:
                    for m in archive.namelist():
                        if not archive.getinfo(m).is_dir():
                            count += elf(n+"/"+m, archive.read(m))
        assert count > 0, (path, "No 64-bit ELF load segments")
        print(f"{path}: verified engine SHA-256, no bundled FFmpeg, {count} 16 KiB-aligned ELF load segments")
