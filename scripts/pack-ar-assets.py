"""Packs the AR assets smaller without changing anything they draw or play (2026-12-02).

    python scripts/pack-ar-assets.py            # pack what isn't packed yet, checking each
    python scripts/pack-ar-assets.py --measure  # say what each would save, change nothing

What it does, and why the app reads back exactly the same numbers, pixels and samples:

- Meshes ("OTSM" 1 -> 2: the Nowedonah monument, the sky archer). The same 16-bit positions,
  8-bit normals and 16-bit texture places, stored as differences from the vertex before, each
  axis in its own run and low bytes apart from high bytes, so the APK's zip squeezes them far
  better. The monument's vertices are put in the order its triangles first use them (it has no
  other per-vertex file); the triangles, and the order they are drawn in, are unchanged. The archer keeps its vertex order (sky-archer-skin.bin is in that order).
  Triangle corners are stored as differences from the corner before (as small varints).
- Cloths ("OTLF" 2 -> 3: the LANDBACK flags, the Shinnecock flags and land banners). The same
  16-bit rest shape, 8-bit shapes and 16-bit weights, stored as differences: the rest shape from
  the point before, each shape across the cloth's grid (less its left and upper neighbours, plus
  the upper left), each weight as the change in its change from frame to frame.
- Pictures with see-through parts (PNG -> lossless WebP: the seal story's figures, three drawer
  tiles). WebP lossless keeps every pixel, colour under transparency too (exact).
- The wigwam fire's crackle (WAV -> FLAC, lossless: the same 16-bit samples).

Every packed file is decoded here again and compared with the original before it is written.
The app reads both the old and the packed forms, so a freshly exported (unpacked) asset still
works; run this again after re-exporting one.
"""
import hashlib
import os
import struct
import sys
import wave
import zlib
from io import BytesIO

import numpy as np

AR = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets', 'ar')

# Meshes whose vertices may be reordered (no other file depends on their order).
REORDER = {'monument-marsh.bin', 'shinnecock-seal.bin'}
MESHES = ['monument-marsh.bin', 'sky-archer.bin', 'shinnecock-seal.bin']
PNGS = ['seal/sprite-native.png', 'seal/sprite-colonist.png', 'seal/sprite-rowboat.png', 'seal/sprite-ship.png',
        'monument-marsh-tile.png', 'sky-archer-tile.png', 'billboard/tile.png', 'shinnecock-seal-tile.png']
SOUNDS = ['sound/fire-crackle.wav']


def cloths():
    out = []
    for folder in ('landback', 'cloth'):
        for name in sorted(os.listdir(os.path.join(AR, folder))):
            if name.endswith('.bin'):
                out.append(folder + '/' + name)
    return out


# --- small helpers -------------------------------------------------------------------------

def zig16(v):
    """Differences of int values taken as 16-bit (wrapping), folded to unsigned 16-bit."""
    d = np.diff(v.astype(np.int64), prepend=0)
    d = ((d + 32768) % 65536) - 32768
    return ((d << 1) ^ (d >> 63)) & 0xffff


def planes16(z):
    z = z.astype(np.uint32)
    return (z & 0xff).astype(np.uint8).tobytes() + (z >> 8).astype(np.uint8).tobytes()


def unplanes16(b, o, n, unsigned):
    lo = np.frombuffer(b, np.uint8, n, o).astype(np.int64)
    hi = np.frombuffer(b, np.uint8, n, o + n).astype(np.int64)
    z = lo | (hi << 8)
    d = (z >> 1) ^ -(z & 1)
    v = np.cumsum(d) % 65536
    if not unsigned:
        v = np.where(v >= 32768, v - 65536, v)
    return v, o + 2 * n


def zig8(v):
    d = np.diff(v.astype(np.int64), prepend=0)
    d = ((d + 128) % 256) - 128
    return (((d << 1) ^ (d >> 63)) & 0xff).astype(np.uint8)


def unzig8(b, o, n):
    z = np.frombuffer(b, np.uint8, n, o).astype(np.int64)
    d = (z >> 1) ^ -(z & 1)
    v = np.cumsum(d) % 256
    return np.where(v >= 128, v - 256, v), o + n


def varints(values):
    out = bytearray()
    for c in values:
        c = int(c)
        while c >= 0x80:
            out.append((c & 0x7f) | 0x80)
            c >>= 7
        out.append(c)
    return bytes(out)


def unvarints(b, o, n):
    out = np.empty(n, np.int64)
    for k in range(n):
        c = 0
        shift = 0
        while True:
            x = b[o]
            o += 1
            c |= (x & 0x7f) << shift
            if x < 0x80:
                break
            shift += 7
        out[k] = c
    return out, o


def zipped(b):
    return len(zlib.compress(b, 9))


# --- meshes ------------------------------------------------------------------------------------

VERTEX = np.dtype([('p', '<i2', 3), ('n', 'i1', 3), ('pad', 'u1'), ('uv', '<u2', 2)])


def read_mesh(b):
    magic, version, count = struct.unpack_from('<iii', b, 0)
    assert magic == 0x4d53544f
    o = 12
    parts = []
    if version == 1:
        for _ in range(count):
            shiny, nv, ni = struct.unpack_from('<iii', b, o)
            o += 12
            rec = np.frombuffer(b, VERTEX, nv, o)
            o += nv * VERTEX.itemsize
            idx = np.frombuffer(b, '<u2', ni, o).astype(np.int64)
            o += ni * 2
            parts.append((shiny, rec['p'].astype(np.int64), rec['n'].astype(np.int64),
                          rec['uv'].astype(np.int64), idx))
    elif version == 2:
        for _ in range(count):
            shiny, nv, ni = struct.unpack_from('<iii', b, o)
            o += 12
            p = np.empty((nv, 3), np.int64)
            n = np.empty((nv, 3), np.int64)
            uv = np.empty((nv, 2), np.int64)
            for k in range(3):
                p[:, k], o = unplanes16(b, o, nv, False)
            for k in range(3):
                n[:, k], o = unzig8(b, o, nv)
            for k in range(2):
                uv[:, k], o = unplanes16(b, o, nv, True)
            codes, o = unvarints(b, o, ni)
            idx = np.cumsum((codes >> 1) ^ -(codes & 1))
            parts.append((shiny, p, n, uv, idx))
    else:
        raise ValueError('mesh version %d' % version)
    assert o == len(b), (o, len(b))
    return version, parts


def write_mesh(parts, reorder):
    out = [struct.pack('<iii', 0x4d53544f, 2, len(parts))]
    for shiny, p, n, uv, idx in parts:
        if reorder:
            first = np.full(len(p), -1, np.int64)
            order = []
            for i in idx:
                if first[i] < 0:
                    first[i] = len(order)
                    order.append(i)
            for i in range(len(p)):
                if first[i] < 0:
                    first[i] = len(order)
                    order.append(i)
            order = np.array(order, np.int64)
            p, n, uv, idx = p[order], n[order], uv[order], first[idx]
        out.append(struct.pack('<iii', shiny, len(p), len(idx)))
        for k in range(3):
            out.append(planes16(zig16(p[:, k])))
        for k in range(3):
            out.append(zig8(n[:, k]).tobytes())
        for k in range(2):
            out.append(planes16(zig16(uv[:, k])))
        d = np.diff(idx.astype(np.int64), prepend=0)
        out.append(varints((d << 1) ^ (d >> 63)))
    return b''.join(out)


def drawn(parts):
    """What the app builds from a mesh: each part's triangles as corner records, in drawn order."""
    out = []
    for shiny, p, n, uv, idx in parts:
        corners = np.concatenate([p, n, uv], axis=1)[idx]
        out.append((shiny, corners.tobytes()))
    return out


# --- cloths -------------------------------------------------------------------------------------

def read_cloth(b):
    magic, version, cols, rows, frames, fps, comps = struct.unpack_from('<7i', b, 0)
    assert magic == 0x464c544f
    loop = b[28:32]
    o = 32
    n = cols * rows
    if version == 2:
        mean = np.frombuffer(b, '<i2', n * 3, o).astype(np.int64).reshape(n, 3)
        o += n * 6
        s1 = b[o:o + comps * 4]
        o += comps * 4
        basis = np.frombuffer(b, 'i1', comps * n * 3, o).astype(np.int64).reshape(comps, n, 3)
        o += comps * n * 3
        s2 = b[o:o + comps * 4]
        o += comps * 4
        w = np.frombuffer(b, '<i2', frames * comps, o).astype(np.int64).reshape(frames, comps)
        o += frames * comps * 2
    elif version == 3:
        mean = np.empty((n, 3), np.int64)
        for k in range(3):
            mean[:, k], o = unplanes16(b, o, n, False)
        s1 = b[o:o + comps * 4]
        o += comps * 4
        basis = np.empty((comps, n, 3), np.int64)
        for c in range(comps):
            for k in range(3):
                z = np.frombuffer(b, np.uint8, n, o).astype(np.int64).reshape(rows, cols)
                o += n
                g = np.cumsum(np.cumsum((z >> 1) ^ -(z & 1), axis=1), axis=0) % 256
                basis[c, :, k] = np.where(g >= 128, g - 256, g).ravel()
        s2 = b[o:o + comps * 4]
        o += comps * 4
        w = np.empty((frames, comps), np.int64)
        for c in range(comps):
            lo = np.frombuffer(b, np.uint8, frames, o).astype(np.int64)
            hi = np.frombuffer(b, np.uint8, frames, o + frames).astype(np.int64)
            o += 2 * frames
            z = lo | (hi << 8)
            v = np.cumsum(np.cumsum((z >> 1) ^ -(z & 1))) % 65536
            w[:, c] = np.where(v >= 32768, v - 65536, v)
    else:
        raise ValueError('cloth version %d' % version)
    assert o == len(b), (o, len(b))
    return version, dict(cols=cols, rows=rows, frames=frames, fps=fps, comps=comps, loop=loop,
                         mean=mean, s1=s1, basis=basis, s2=s2, w=w)


def write_cloth(c):
    out = [struct.pack('<7i', 0x464c544f, 3, c['cols'], c['rows'], c['frames'], c['fps'], c['comps']), c['loop']]
    for k in range(3):
        out.append(planes16(zig16(c['mean'][:, k])))
    out.append(c['s1'])
    for comp in range(c['comps']):
        for k in range(3):
            # across the grid: each value less its left and upper neighbours plus the upper left
            g = np.pad(c['basis'][comp, :, k].reshape(c['rows'], c['cols']), ((1, 0), (1, 0)))
            d = g[1:, 1:] - g[1:, :-1] - g[:-1, 1:] + g[:-1, :-1]
            d = ((d + 128) % 256) - 128
            out.append((((d << 1) ^ (d >> 63)) & 0xff).astype(np.uint8).tobytes())
    out.append(c['s2'])
    for comp in range(c['comps']):
        # frame to frame: the change in each weight's change
        d = np.diff(np.diff(c['w'][:, comp], prepend=0), prepend=0)
        d = ((d + 32768) % 65536) - 32768
        out.append(planes16(((d << 1) ^ (d >> 63)) & 0xffff))
    return b''.join(out)


def same_cloth(a, b):
    return all(np.array_equal(a[k], b[k]) if isinstance(a[k], np.ndarray) else a[k] == b[k] for k in a)


# --- FLAC (lossless; fixed predictors, Rice-coded residuals) -------------------------------

class Bits:
    def __init__(self):
        self.out = bytearray()
        self.acc = 0
        self.n = 0

    def put(self, value, bits):
        if bits == 0:
            return
        self.acc = (self.acc << bits) | (value & ((1 << bits) - 1))
        self.n += bits
        while self.n >= 8:
            self.n -= 8
            self.out.append((self.acc >> self.n) & 0xff)
        self.acc &= (1 << self.n) - 1

    def align(self):
        if self.n:
            self.put(0, 8 - self.n)


def crc8(data):
    c = 0
    for x in data:
        c ^= x
        for _ in range(8):
            c = ((c << 1) ^ 0x07) & 0xff if c & 0x80 else (c << 1) & 0xff
    return c


def crc16(data):
    c = 0
    for x in data:
        c ^= x << 8
        for _ in range(8):
            c = ((c << 1) ^ 0x8005) & 0xffff if c & 0x8000 else (c << 1) & 0xffff
    return c


def utf8_number(n):
    if n < 0x80:
        return bytes([n])
    if n < 0x800:
        return bytes([0xc0 | (n >> 6), 0x80 | (n & 0x3f)])
    if n < 0x10000:
        return bytes([0xe0 | (n >> 12), 0x80 | ((n >> 6) & 0x3f), 0x80 | (n & 0x3f)])
    raise ValueError(n)


def residual(x, order):
    x = x.astype(np.int64)
    if order == 0:
        return x
    if order == 1:
        return x[1:] - x[:-1]
    if order == 2:
        return x[2:] - 2 * x[1:-1] + x[:-2]
    if order == 3:
        return x[3:] - 3 * x[2:-1] + 3 * x[1:-2] - x[:-3]
    return x[4:] - 4 * x[3:-1] + 6 * x[2:-2] - 4 * x[1:-3] + x[:-4]


def rice_cost(u, k):
    return int(np.sum(u >> k)) + len(u) * (k + 1)


def encode_flac(samples, rate, block=4096):
    """Mono 16-bit samples -> FLAC bytes."""
    total = len(samples)
    md5 = hashlib.md5(samples.astype('<i2').tobytes()).digest()
    frames = []
    for number, start in enumerate(range(0, total, block)):
        x = samples[start:start + block].astype(np.int64)
        size = len(x)
        head = Bits()
        head.put(0b11111111111110, 14)
        head.put(0, 1)
        head.put(0, 1)  # fixed block size
        code = 0b1100 if size == 4096 else 0b0111
        head.put(code, 4)
        head.put(0b0110 if rate == 22050 else 0, 4)
        head.put(0, 4)  # mono
        head.put(0b100, 3)  # 16 bits a sample
        head.put(0, 1)
        for byte in utf8_number(number):
            head.put(byte, 8)
        if code == 0b0111:
            head.put(size - 1, 16)
        header = bytes(head.out)
        header += bytes([crc8(header)])
        best = None
        for order in range(0, min(4, size - 1) + 1):
            r = residual(x, order)
            u = np.where(r >= 0, 2 * r, -2 * r - 1)
            # one Rice parameter per partition (partition order up to 4, sizes must divide)
            for porder in range(0, 5):
                if size % (1 << porder) or (size >> porder) <= order:
                    break
                part = size >> porder
                cost = 0
                params = []
                for p in range(1 << porder):
                    seg = u[max(0, p * part - order):(p + 1) * part - order]
                    k = min(range(15), key=lambda k: rice_cost(seg, k))
                    params.append(k)
                    cost += 4 + rice_cost(seg, k)
                cost += order * 16
                if best is None or cost < best[0]:
                    best = (cost, order, porder, params, u)
        cost, order, porder, params, u = best
        if cost >= size * 16:
            body = Bits()
            body.out = bytearray(header)
            body.put(0, 1)
            body.put(0b000001, 6)
            body.put(0, 1)
            for s in x:
                body.put(int(s), 16)
        else:
            body = Bits()
            body.out = bytearray(header)
            body.put(0, 1)
            body.put(0b001000 | order, 6)
            body.put(0, 1)
            for s in x[:order]:
                body.put(int(s), 16)
            body.put(0, 2)  # Rice, 4-bit parameters
            body.put(porder, 4)
            part = size >> porder
            for p in range(1 << porder):
                k = params[p]
                body.put(k, 4)
                seg = u[max(0, p * part - order):(p + 1) * part - order]
                for v in seg:
                    v = int(v)
                    q = v >> k
                    body.put(0, q)  # q zeros, then a one
                    body.put(1, 1)
                    body.put(v & ((1 << k) - 1), k)
        body.align()
        frame = bytes(body.out)
        frames.append(frame + struct.pack('>H', crc16(frame)))
    info = struct.pack('>HH', block, block) + b'\0\0\0' + b'\0\0\0'
    packed = (rate << 44) | (0 << 41) | (15 << 36) | total
    info += packed.to_bytes(8, 'big') + md5
    return b'fLaC' + bytes([0x80, 0, 0, len(info)]) + info + b''.join(frames)


def decode_flac(b):
    """Enough of a FLAC decoder for what encode_flac writes (to check it)."""
    assert b[:4] == b'fLaC'
    o = 4
    while True:
        last = b[o] & 0x80
        length = int.from_bytes(b[o + 1:o + 4], 'big')
        if b[o] & 0x7f == 0:
            info = b[o + 4:o + 4 + length]
        o += 4 + length
        if last:
            break
    packed = int.from_bytes(info[10:18], 'big')
    total = packed & ((1 << 36) - 1)
    rate = packed >> 44
    out = []

    class Reader:
        def __init__(self, data, at):
            self.data = data
            self.bit = at * 8

        def get(self, n):
            v = 0
            for _ in range(n):
                v = (v << 1) | ((self.data[self.bit >> 3] >> (7 - (self.bit & 7))) & 1)
                self.bit += 1
            return v

        def signed(self, n):
            v = self.get(n)
            return v - (1 << n) if v >> (n - 1) else v

    while o < len(b):
        start = o
        r = Reader(b, o)
        assert r.get(14) == 0b11111111111110
        r.get(2)
        code = r.get(4)
        r.get(4)
        assert r.get(4) == 0 and r.get(3) == 0b100
        r.get(1)
        first = r.get(8)
        extra = 0 if first < 0x80 else (1 if first < 0xe0 else 2)
        r.get(8 * extra)
        size = 4096 if code == 0b1100 else r.get(16) + 1
        header_crc = crc8(b[start:r.bit >> 3])
        assert r.get(8) == header_crc
        r.get(1)
        kind = r.get(6)
        r.get(1)
        if kind == 1:
            x = [r.signed(16) for _ in range(size)]
        else:
            order = kind & 7
            x = [r.signed(16) for _ in range(order)]
            assert r.get(2) == 0
            porder = r.get(4)
            part = size >> porder
            res = []
            for p in range(1 << porder):
                k = r.get(4)
                count = part - (order if p == 0 else 0)
                for _ in range(count):
                    q = 0
                    while r.get(1) == 0:
                        q += 1
                    v = (q << k) | r.get(k)
                    res.append((v >> 1) ^ -(v & 1))
            for e in res:
                n = len(x)
                if order == 0:
                    pred = 0
                elif order == 1:
                    pred = x[n - 1]
                elif order == 2:
                    pred = 2 * x[n - 1] - x[n - 2]
                elif order == 3:
                    pred = 3 * x[n - 1] - 3 * x[n - 2] + x[n - 3]
                else:
                    pred = 4 * x[n - 1] - 6 * x[n - 2] + 4 * x[n - 3] - x[n - 4]
                x.append(pred + e)
        if r.bit & 7:
            r.get(8 - (r.bit & 7))
        end = r.bit >> 3
        assert struct.unpack('>H', b[end:end + 2])[0] == crc16(b[start:end])
        o = end + 2
        out.extend(x)
    samples = np.array(out, np.int64)
    assert len(samples) == total
    return rate, samples


# --- the run --------------------------------------------------------------------------------

def main():
    measure = '--measure' in sys.argv
    saved = 0

    def report(name, before, after):
        nonlocal saved
        saved += before - after
        print('%-34s %8d -> %8d in the APK (%+d)' % (name, before, after, after - before))

    for name in MESHES:
        path = os.path.join(AR, name)
        b = open(path, 'rb').read()
        version, parts = read_mesh(b)
        if version != 1:
            print('%-34s already packed' % name)
            continue
        packed = write_mesh(parts, name in REORDER)
        again = read_mesh(packed)[1]
        assert drawn(again) == drawn(parts), name + ': what it draws changed'
        report(name, zipped(b), zipped(packed))
        if not measure:
            open(path, 'wb').write(packed)

    for name in cloths():
        path = os.path.join(AR, name)
        b = open(path, 'rb').read()
        version, c = read_cloth(b)
        if version != 2:
            print('%-34s already packed' % name)
            continue
        packed = write_cloth(c)
        assert same_cloth(read_cloth(packed)[1], c), name + ': its numbers changed'
        report(name, zipped(b), zipped(packed))
        if not measure:
            open(path, 'wb').write(packed)

    from PIL import Image
    for name in PNGS:
        path = os.path.join(AR, name)
        if not os.path.exists(path):
            print('%-34s already WebP' % name)
            continue
        im = Image.open(path)
        im.load()
        out = BytesIO()
        im.save(out, 'WEBP', lossless=True, quality=100, method=6, exact=True)
        back = Image.open(BytesIO(out.getvalue()))
        back.load()
        assert back.mode == im.mode and np.array_equal(np.asarray(back), np.asarray(im)), name + ': pixels changed'
        report(name, os.path.getsize(path), len(out.getvalue()))
        if not measure:
            open(path[:-4] + '.webp', 'wb').write(out.getvalue())
            os.remove(path)

    for name in SOUNDS:
        path = os.path.join(AR, name)
        if not os.path.exists(path):
            print('%-34s already FLAC' % name)
            continue
        with wave.open(path) as w:
            assert w.getnchannels() == 1 and w.getsampwidth() == 2 and w.getframerate() == 22050
            samples = np.frombuffer(w.readframes(w.getnframes()), '<i2').astype(np.int64)
            rate = w.getframerate()
        flac = encode_flac(samples, rate)
        back_rate, back = decode_flac(flac)
        assert back_rate == rate and np.array_equal(back, samples), name + ': samples changed'
        report(name, os.path.getsize(path), len(flac))
        if not measure:
            open(path[:-4] + '.flac', 'wb').write(flac)
            os.remove(path)

    print('saves %d bytes (%.2f MB) in the APK' % (saved, saved / 1e6))


if __name__ == '__main__':
    main()
