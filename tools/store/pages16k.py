"""Google Play needs native libraries that work with 16 KB memory pages. Checks every 64-bit .so in an APK or AAB."""
import struct
import sys
import zipfile

bad = 0
z = zipfile.ZipFile(sys.argv[1])
for n in z.namelist():
    if not n.endswith('.so') or not ('arm64' in n or 'x86_64' in n):
        continue
    b = z.read(n)
    off, = struct.unpack_from('<Q', b, 32)
    size, count = struct.unpack_from('<HH', b, 54)
    align = min(struct.unpack_from('<Q', b, off + i * size + 48)[0] for i in range(count) if struct.unpack_from('<I', b, off + i * size)[0] == 1)
    print('ok   ' if align >= 16384 else 'BAD  ', n, align)
    bad |= align < 16384
sys.exit(bad)
