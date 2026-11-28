#!/usr/bin/env python3
"""hakuX DS: reverse-engineering tools for Xbox guest memory snapshots.

  snapdiff.py diff --on A.snap [B.snap ...] --off C.snap [D.snap ...]
        addresses whose value is the same in every --on snapshot and differs
        from it in every --off one. --unchanged: the --off snapshots also
        agree with each other (a clean two-state value); --changed: they
        don't (fixed while on, moving while off).
  snapdiff.py bits S1.snap S2.snap ...
        addresses whose bits are only ever set along the ordered series
        (each value contains the one before), changing at least once.
  snapdiff.py find --u8|--u16|--u32|--f32|--utf16|--ascii VALUE FILE.snap
        guest virtual addresses holding VALUE (numbers aligned to their
        size; --f32 within --tol; strings anywhere, UTF-16LE for --utf16).
  snapdiff.py inspect FILE.snap [--team 0|1]
        NFL 2K5 (USA)'s known play-call, line and player structures, read
        with the offsets of ds/docs/nfl2k5.md: each field decoded beside its
        raw bytes.
  snapdiff.py test
        the self-test (synthetic snapshots only; no game data needed).

Common options: --size 1|2|4 (diff, bits; default 1), --range START:END
(guest virtual addresses, hex; default all mapped), --max N (lines printed,
default 60).

Inputs: the PC harness's snapshots (HXSNAP1: pc/drive.py snap), the Duo's
(HXSNAP2: debug.hakux.ds.dumpseq) and raw physical RAM dumps (.bin:
debug.hakux.ds.dump), read through the Xbox's 0x80000000 window onto
physical RAM. Standard library only. Everything these files hold is the
game's: they stay out of the repository.
"""
import argparse
import os
import struct
import sys
import tempfile

PAGE = 4096
WINDOW = 0x80000000  # the Xbox kernel's view of physical RAM: VA = WINDOW + PA


class Snap:
    """Guest memory by virtual address: page VA -> (buffer, offset of the page in it)."""

    def __init__(self, path):
        self.path = path
        d = open(path, "rb").read()
        self.d = d
        self.page = {}
        if d[:8] == b"HXSNAP1\0":
            n = struct.unpack_from("<I", d, 8)[0]
            first = 12 + 4 * n
            for i, va in enumerate(struct.unpack_from("<%dI" % n, d, 12)):
                self.page[va] = first + PAGE * i
        elif d[:8] == b"HXSNAP2\0":
            n, ram = struct.unpack_from("<II", d, 8)
            first = 16 + 8 * n
            pairs = struct.unpack_from("<%dI" % (2 * n), d, 16)
            for i in range(n):
                va, pa = pairs[2 * i], pairs[2 * i + 1]
                if pa + PAGE <= ram:
                    self.page[va] = first + pa
        elif len(d) % PAGE == 0 and not d[:6] == b"HXSNAP":
            for pa in range(0, len(d), PAGE):  # raw physical RAM
                self.page[WINDOW + pa] = pa
        else:
            raise ValueError("%s: not a snapshot (HXSNAP1, HXSNAP2) or a raw RAM dump" % path)

    def mapped(self, va):
        return (va & ~(PAGE - 1)) in self.page

    def read(self, va, n):
        out = bytearray()
        while n > 0:
            base = va & ~(PAGE - 1)
            if base not in self.page:
                raise KeyError("0x%08X isn't mapped in %s" % (va, os.path.basename(self.path)))
            p = self.page[base] + (va - base)
            k = min(n, PAGE - (va - base))
            out += self.d[p:p + k]
            va += k
            n -= k
        return bytes(out)

    def page_bytes(self, va):
        p = self.page[va]
        return self.d[p:p + PAGE]

    def u8(self, va): return self.read(va, 1)[0]
    def u16(self, va): return struct.unpack("<H", self.read(va, 2))[0]
    def u32(self, va): return struct.unpack("<I", self.read(va, 4))[0]
    def f32(self, va): return struct.unpack("<f", self.read(va, 4))[0]

    def wstr(self, va, n=48):
        """A UTF-16LE string at va, to its NUL; None if unmapped."""
        out = []
        try:
            for i in range(n):
                c = self.u16(va + 2 * i)
                if c == 0:
                    break
                out.append(chr(c))
        except KeyError:
            return None if not out else "".join(out)
        return "".join(out)


def parse_range(s):
    if not s:
        return 0, 1 << 32
    a, b = s.split(":")
    return int(a, 16), int(b, 16)


def common_pages(snaps, rng):
    lo, hi = rng
    vas = set(snaps[0].page)
    for s in snaps[1:]:
        vas &= set(s.page)
    return sorted(v for v in vas if v + PAGE > lo and v < hi)


FMT = {1: "B", 2: "H", 4: "I"}


def values(page, size):
    return struct.unpack("<%d%s" % (PAGE // size, FMT[size]), page)


def in_range(va, rng):
    return rng[0] <= va < rng[1]


def cmd_diff(on, off, size=1, rng=(0, 1 << 32), mode=None):
    """[(va, on value, [off values])]: on all equal, each off different; mode 'changed'/'unchanged' as documented."""
    out = []
    for va in common_pages(on + off, rng):
        ref = on[0].page_bytes(va)
        if any(s.page_bytes(va) != ref for s in on[1:]):
            ons = [values(s.page_bytes(va), size) for s in on]
        else:
            ons = None
        offp = [s.page_bytes(va) for s in off]
        if any(p == ref for p in offp):
            continue  # an off page equal to the on page: no address in it can qualify
        r = values(ref, size)
        ofs = [values(p, size) for p in offp]
        for k in range(len(r)):
            v = r[k]
            if ons and any(o[k] != v for o in ons[1:]):
                continue
            ov = [o[k] for o in ofs]
            if any(x == v for x in ov):
                continue
            if mode == "unchanged" and len(set(ov)) != 1:
                continue
            if mode == "changed" and len(set(ov)) == 1:
                continue
            a = va + k * size
            if in_range(a, rng):
                out.append((a, v, ov))
    return out


def cmd_bits(series, size=1, rng=(0, 1 << 32)):
    """[(va, [values])]: each value's bits a superset of the one before, at least one change."""
    out = []
    for va in common_pages(series, rng):
        pages = [s.page_bytes(va) for s in series]
        if all(p == pages[0] for p in pages[1:]):
            continue
        vs = [values(p, size) for p in pages]
        for k in range(len(vs[0])):
            seq = [v[k] for v in vs]
            if len(set(seq)) < 2:
                continue
            if all(seq[i] & seq[i + 1] == seq[i] for i in range(len(seq) - 1)):
                a = va + k * size
                if in_range(a, rng):
                    out.append((a, seq))
    return out


def runs(snap, rng):
    """Contiguous runs of mapped pages: [(first va, bytes)], so finds see across page boundaries."""
    vas = [v for v in sorted(snap.page) if v + PAGE > rng[0] and v < rng[1]]
    out, start, buf, prev = [], None, bytearray(), None
    for v in vas:
        if prev is not None and v != prev + PAGE:
            out.append((start, bytes(buf)))
            buf = bytearray()
            start = None
        if start is None:
            start = v
        buf += snap.page_bytes(v)
        prev = v
    if start is not None:
        out.append((start, bytes(buf)))
    return out


def find_bytes(snap, pat, align=1, rng=(0, 1 << 32), limit=1000, offset=0):
    """VAs where pat occurs (its first byte at va - offset aligned to align)."""
    hits = []
    for start, b in runs(snap, rng):
        p = b.find(pat)
        while p >= 0 and len(hits) < limit:
            a = start + p - offset
            if (a % align) == 0 and in_range(a, rng):
                hits.append(a)
            p = b.find(pat, p + 1)
    return sorted(set(hits))


def find_f32(snap, v, tol, rng=(0, 1 << 32), limit=1000):
    """VAs (4-aligned) of floats within tol of v: candidates by their top 16 bits, then checked."""
    lo, hi = v - tol, v + tol
    tops = set()
    if lo == hi or (lo > 0) == (hi > 0) or lo == 0 or hi == 0:
        a = struct.unpack("<I", struct.pack("<f", lo))[0] >> 16
        b = struct.unpack("<I", struct.pack("<f", hi))[0] >> 16
        tops = set(range(min(a, b), max(a, b) + 1))
    if not tops or len(tops) > 16:  # a wide tolerance: every word looked at
        hits = []
        for start, buf in runs(snap, rng):
            for k, (x,) in enumerate(struct.iter_unpack("<f", buf[:len(buf) // 4 * 4])):
                if lo <= x <= hi and in_range(start + 4 * k, rng):
                    hits.append(start + 4 * k)
                    if len(hits) >= limit:
                        return hits
        return hits
    hits = []
    for t in tops:
        for a in find_bytes(snap, struct.pack("<H", t), align=4, rng=rng, limit=limit * 64, offset=2):
            if snap.mapped(a) and lo <= snap.f32(a) <= hi:
                hits.append(a)
    return sorted(set(hits))[:limit]


def cmd_find(snap, kind, value, rng=(0, 1 << 32), tol=0.01, limit=1000):
    if kind == "f32":
        return find_f32(snap, float(value), tol, rng, limit)
    if kind in ("u8", "u16", "u32"):
        size = {"u8": 1, "u16": 2, "u32": 4}[kind]
        n = int(value, 0) if isinstance(value, str) else int(value)
        return find_bytes(snap, struct.pack("<" + FMT[size], n & ((1 << (8 * size)) - 1)), size, rng, limit)
    if kind == "utf16":
        return find_bytes(snap, value.encode("utf-16-le"), 1, rng, limit)
    if kind == "ascii":
        return find_bytes(snap, value.encode("latin-1"), 1, rng, limit)
    raise ValueError(kind)


# ---- NFL 2K5 (USA), title 53450030 v1: the offsets of ds/docs/nfl2k5.md ----

TEAM = 0xD14
SHOWN, SCREEN, COUNT, ITEMS, ITEM, CALLER = 0xB70B2C, 0xB70090, 0xB700A8, 0xB700B0, 0x2C, 0xB70B4C
PAUSED, PHASE = 0xA8BE00, 0xB65C20
CALLS, CALLS_TEAM = 0xAABCD0, 0xD0
BALL, DIRECTION, SITUATION = 0xBDFBF0, 0xBDFBE0, 0xB34250
STADIUM_FILE, HOME_FILE, AWAY_FILE = 0xB306D0, 0xB30750, 0xB30770
ONFIELD, ONFIELD_STEP = (0xB3F62C, 0xB3F2BC), 0x50
FORMATION = 0xB4
PLAYBOOK_TAG = 0x59414C50  # "PLAY"
POSITIONS = {0x00: "QB", 0x01: "K", 0x02: "P", 0x03: "WR", 0x04: "CB", 0x05: "FS", 0x06: "SS", 0x07: "RB",
             0x08: "FB", 0x09: "TE", 0x0A: "OLB", 0x0B: "ILB", 0x0C: "C", 0x0D: "G", 0x0E: "T", 0x0F: "DT",
             0x10: "DE"}  # the roster record's +0x35 (NFL2K5Tool's order; unverified beyond QB = 0)


class Out:
    def __init__(self, s):
        self.s = s
        self.lines = []

    def raw(self, va, n):
        try:
            return self.s.read(va, n).hex(" ")
        except KeyError:
            return "unmapped"

    def field(self, va, n, label, value):
        self.lines.append("  %08X  %-24s %-36s %s" % (va, label, value, self.raw(va, n)))

    def head(self, text):
        self.lines.append(text)


def name_of(s, rec):
    """A record's name: its first u32 points to UTF-16."""
    if not rec or not s.mapped(rec):
        return None
    p = s.u32(rec)
    return s.wstr(p) if p and s.mapped(p) else None


def safe(f, *a):
    try:
        return f(*a)
    except KeyError:
        return None


def spots(s, rec):
    b = s.read(rec, FORMATION)
    places = list(b[8:13])
    buttons = {}
    if all(p < 11 for p in places) and len(set(places)) == 5:
        buttons = {p: "ABXYL"[i] for i, p in enumerate(places)}
    out = []
    for i in range(11):
        o = 0x1A + 14 * i
        if b[o] != 0:
            return None
        x, = struct.unpack_from("<h", b, o + 2)
        y, = struct.unpack_from("<h", b, o + 8)
        out.append((b[o + 1] >> 4, -x, y, buttons.get(i)))
    return out


def inspect_formation(o, rec, label):
    s = o.s
    o.field(rec, 4, label, repr(name_of(s, rec)))
    o.field(rec + 8, 5, "  receivers A B X Y L", "places " + " ".join(str(b) for b in s.read(rec + 8, 5)))
    sp = safe(spots, s, rec)
    if sp is None:
        o.head("    (not a formation record: a player's first byte isn't 0)")
        return
    for i, (slot, x, y, btn) in enumerate(sp):
        o.field(rec + 0x1A + 14 * i, 14, "  place %d" % i, "slot %d x %d y %d%s" % (slot, x, y, " " + btn if btn else ""))


def inspect_play(o, rec, label):
    s = o.s
    if not rec or not s.mapped(rec):
        o.field(rec, 4, label, "none")
        return
    flags = s.u32(rec + 4)
    o.field(rec, 4, label, repr(name_of(s, rec)))
    o.field(rec + 4, 4, "  flags", "0x%08X %s" % (flags, "run" if s.u8(rec + 5) & 0x80 else "pass"))
    for k in range(11):
        p = s.u32(rec + 12 + 8 * k)
        ops = []
        for i in range(40):
            a = p + 8 * i
            if not p or not s.mapped(a):
                break
            ops.append("%02X" % s.u8(a))
            if s.u8(a + 1) & 2:
                break
        o.field(rec + 8 + 8 * k, 8, "  place %d chain" % k, " ".join(ops) or "-")


def inspect_players(o):
    s = o.s
    for base in ONFIELD:
        o.head("on the field from %08X (each next place 0x50 lower)" % base)
        for i in range(11):
            a = base - ONFIELD_STEP * i
            rec = safe(s.u32, a)
            if not rec or not s.mapped(rec):
                o.field(a, 4, "  place %d" % i, "none")
                continue
            nm = safe(lambda: s.wstr(s.u32(rec + 0x14), 24))
            num = (s.u16(rec + 0x20) >> 3) & 0x7F
            pos = s.u8(rec + 0x35)
            o.field(a, 4, "  place %d" % i, "%s %d (position %s)" % (nm, num, POSITIONS.get(pos, "0x%02X" % pos)))


def cmd_inspect(s, teams=(0, 1)):
    o = Out(s)
    if s.mapped(0x10000):
        cert = s.u32(0x10118)
        o.head("XBE")
        o.field(0x10000, 4, "magic", repr(s.read(0x10000, 4)))
        o.field(0x10118, 4, "certificate", "0x%08X" % cert)
        if s.mapped(cert):
            o.field(cert + 8, 4, "title id", "%08X (NFL 2K5 USA: 53450030)" % s.u32(cert + 8))
            o.field(cert + 0xAC, 4, "version", "%d (expected 1)" % s.u32(cert + 0xAC))
    o.head("game")
    o.field(PAUSED, 4, "pause count", "%s" % safe(s.u32, PAUSED))
    o.field(PHASE, 4, "phase", "%s (1 play calling, 2 at the line)" % safe(s.u32, PHASE))
    o.field(SITUATION + 4, 4, "yards to go", "%s" % safe(s.u32, SITUATION + 4))
    o.field(SITUATION + 0x48, 4, "line to gain z (cm)", "%s" % safe(s.f32, SITUATION + 0x48))
    o.field(BALL, 4, "ball x (cm across)", "%s" % safe(s.f32, BALL))
    o.field(BALL + 8, 4, "ball z (cm from midfield)", "%s" % safe(s.f32, BALL + 8))
    d = safe(s.u8, DIRECTION)
    o.field(DIRECTION, 1, "direction", "%s" % (None if d is None else (1 if 0 < d < 128 else -1)))
    for label, va in (("stadium file", STADIUM_FILE), ("home file", HOME_FILE), ("away file", AWAY_FILE)):
        o.field(va, 16, label, repr(s.wstr(va, 16)))
    for t in teams:
        b = TEAM * t
        if not s.mapped(SHOWN + b):
            continue
        o.head("team %d: play calling" % t)
        shown = s.u32(SHOWN + b)
        o.field(SHOWN + b, 4, "shown", "%d" % shown)
        o.field(SCREEN + b, 4, "screen (depth)", "%d" % s.u32(SCREEN + b))
        count = s.u32(COUNT + b)
        o.field(COUNT + b, 4, "items", "%d" % count)
        c = CALLER + b
        book = s.u32(c)
        tag = safe(s.u32, book + 0xC) if book else None
        o.field(c, 4, "playbook", "0x%08X%s" % (book, " (PLAY)" if tag == PLAYBOOK_TAG else " (no PLAY tag)"))
        o.field(c + 0x10, 2, "page, last page", "%d of %d" % (s.u8(c + 0x10) + 1, s.u8(c + 0x11) + 1))
        o.field(c + 0x12, 2, "sub, last sub", "%d of %d" % (s.u8(c + 0x12) + 1, s.u8(c + 0x13) + 1))
        o.field(c + 0x18, 1, "flipped", "%d" % s.u8(c + 0x18))
        o.field(c + 0x2C, 4, "personnel group", repr(name_of(s, s.u32(c + 0x2C))))
        o.field(c + 0x30, 4, "formation (plays)", repr(name_of(s, s.u32(c + 0x30))))
        if count in (1, 3):
            for k in range(count):
                rec = s.u32(ITEMS + b + ITEM * k)
                if count == 3:
                    inspect_play(o, rec, "item %s" % "XAB"[k])
                else:
                    o.field(ITEMS + b, 4, "item", repr(name_of(s, rec)) if rec else "Favorites (0)")
        form = s.u32(c + 0x30)
        if count == 3 and form and s.mapped(form):
            inspect_formation(o, form, "plays' formation")
        o.head("team %d: the calls in effect (at the line)" % t)
        k = CALLS + CALLS_TEAM * t
        if not s.mapped(k):
            continue
        o.field(k + 0x14, 4, "personnel group", repr(name_of(s, s.u32(k + 0x14))))
        f = s.u32(k + 0x18)
        o.field(k + 0x18, 4, "formation", repr(name_of(s, f)))
        o.field(k + 0x1C, 4, "play / line call", repr(name_of(s, s.u32(k + 0x1C))))
        o.field(k + 0x20, 4, "coverage (defense)", repr(name_of(s, s.u32(k + 0x20))))
        for i in range(3):
            a = k + 0x84 + 12 * i
            o.field(a, 12, "audible %s" % "XAB"[i], "%r in %r" % (name_of(s, s.u32(a)), name_of(s, safe(s.u32, a + 8))))
    inspect_players(o)
    return "\n".join(o.lines)


# ---- the self-test: synthetic memory only ----

class Builder:
    """Guest pages built here, written as HXSNAP1, HXSNAP2 or raw RAM."""

    def __init__(self):
        self.pages = {}

    def page(self, va):
        return self.pages.setdefault(va & ~(PAGE - 1), bytearray(PAGE))

    def put(self, va, b):
        for i, x in enumerate(b):
            self.page(va + i)[(va + i) & (PAGE - 1)] = x
        return self

    def u8(self, va, v): return self.put(va, struct.pack("<B", v & 0xFF))
    def u16(self, va, v): return self.put(va, struct.pack("<H", v & 0xFFFF))
    def u32(self, va, v): return self.put(va, struct.pack("<I", v & 0xFFFFFFFF))
    def f32(self, va, v): return self.put(va, struct.pack("<f", v))
    def w(self, va, text): return self.put(va, text.encode("utf-16-le") + b"\0\0")

    def v1(self, path):
        vas = sorted(self.pages)
        with open(path, "wb") as f:
            f.write(b"HXSNAP1\0" + struct.pack("<I", len(vas)) + struct.pack("<%dI" % len(vas), *vas))
            for v in vas:
                f.write(self.pages[v])
        return path

    def v2(self, path):
        vas = sorted(self.pages)
        ram = bytearray()
        pairs = []
        for i, v in enumerate(vas):
            pairs += [v, PAGE * i]
            ram += self.pages[v]
        with open(path, "wb") as f:
            f.write(b"HXSNAP2\0" + struct.pack("<II", len(vas), len(ram)) + struct.pack("<%dI" % len(pairs), *pairs))
            f.write(ram)
        return path


def play_call_memory():
    """A defense's plays screen in NFL 2K5's layout, built from the documented offsets."""
    b = Builder()
    t = 1
    o = TEAM * t
    book, form, names = 0x00B88DDC, 0x00B90000, 0x00B9B000
    b.u32(SHOWN + o, 1).u32(SCREEN + o, 1).u32(COUNT + o, 3)
    b.u32(CALLER + o, book).u32(book + 0xC, PLAYBOOK_TAG)
    b.u8(CALLER + o + 0x10, 1).u8(CALLER + o + 0x11, 2).u32(CALLER + o + 0x30, form)
    b.u32(form, names).w(names, "4-3")
    for i in range(11):  # a defense: everyone at or past the line
        b.u8(form + 0x1A + 14 * i, 0).u8(form + 0x1A + 14 * i + 1, i << 4).u16(form + 0x1A + 14 * i + 2, 100 * i)
        b.u16(form + 0x1A + 14 * i + 8, 50)
    b.put(form + 8, b"\xff" * 5)
    for k, nm in enumerate(("Loop", "Twist", "Loop")):
        rec = 0x00B91000 + 0x60 * k
        b.u32(ITEMS + o + ITEM * k, rec).u32(rec, names + 0x100 + 0x20 * k).w(names + 0x100 + 0x20 * k, nm)
        b.u8(rec + 5, 0x80 if k == 1 else 0x20)
    b.u32(PAUSED, 0).u32(PHASE, 1).f32(BALL, 281.94).f32(BALL + 8, 1828.8).u8(DIRECTION, 0xFF)
    b.w(STADIUM_FILE, "s32ad.iff")
    return b


def self_test():
    failures = []

    def check(what, got, want):
        if got != want:
            failures.append("%s: got %r, want %r" % (what, got, want))

    tmp = tempfile.mkdtemp(prefix="snapdiff-test-")
    try:
        # the three formats read alike
        b = Builder().u32(0x10000, 0x48454258).w(0x20FFC, "Base Bunch").f32(0xBDFBF8, 1828.8)
        for fmt in ("v1", "v2"):
            s = Snap(getattr(b, fmt)(os.path.join(tmp, "a.%s.snap" % fmt)))
            check(fmt + " u32", s.u32(0x10000), 0x48454258)
            check(fmt + " string across a page", s.wstr(0x20FFC), "Base Bunch")
            check(fmt + " find utf16 across a page", cmd_find(s, "utf16", "Bunch"), [0x20FFC + 10])
            check(fmt + " find f32", cmd_find(s, "f32", "1828.8"), [0xBDFBF8])
            check(fmt + " find u32", cmd_find(s, "u32", "0x48454258"), [0x10000])
            check(fmt + " find ascii none", cmd_find(s, "ascii", "Bunch"), [])
        raw = os.path.join(tmp, "r.bin")
        with open(raw, "wb") as f:
            f.write(bytes(PAGE) + b"\x07\x00\x00\x00" + bytes(PAGE - 4))
        check("raw dump through the window", Snap(raw).u32(WINDOW + PAGE), 7)

        # diff: a flag 1 while on, 0 while off; a counter fixed on, moving off; noise everywhere
        def flags(flag, counter, noise):
            return Builder().u8(0x1000, flag).u8(0x1001, counter).u8(0x1002, noise).u8(0x2000, 9)
        on = [Snap(flags(1, 5, n).v1(os.path.join(tmp, "on%d.snap" % n))) for n in (1, 2)]
        off = [Snap(flags(0, c, n).v1(os.path.join(tmp, "off%d.snap" % n))) for n, c in ((3, 6), (4, 7))]
        check("diff", [(a, v) for a, v, _ in cmd_diff(on, off)], [(0x1000, 1), (0x1001, 5)])
        check("diff --unchanged", [a for a, _, _ in cmd_diff(on, off, mode="unchanged")], [0x1000])
        check("diff --changed", [a for a, _, _ in cmd_diff(on, off, mode="changed")], [0x1001])
        check("diff --size 2", [a for a, _, _ in cmd_diff(on, off, size=2)], [0x1000])
        check("diff --range", cmd_diff(on, off, rng=(0x1001, 0x1002)), [(0x1001, 5, [6, 7])])

        # bits: a set of flags gaining bits along the series, one losing one
        series = []
        for i, (gain, lose) in enumerate(((0x01, 0x03), (0x03, 0x01), (0x07, 0x01))):
            series.append(Snap(Builder().u8(0x3000, gain).u8(0x3001, lose).v1(os.path.join(tmp, "s%d.snap" % i))))
        check("bits", cmd_bits(series), [(0x3000, [1, 3, 7])])

        # inspect: the documented layout read back
        text = cmd_inspect(Snap(play_call_memory().v1(os.path.join(tmp, "pc.snap"))), teams=(1,))
        for want in ("'4-3'", "'Twist'", "run", "2 of 3", "281.94", "1828.8", "'s32ad.iff'", "(PLAY)"):
            if want not in text:
                failures.append("inspect: %r not in its output" % want)
    finally:
        for f in os.listdir(tmp):
            os.remove(os.path.join(tmp, f))
        os.rmdir(tmp)
    for f in failures:
        print("FAIL", f)
    print("snapdiff self-test: %s" % ("ok" if not failures else "%d failed" % len(failures)))
    return 0 if not failures else 1


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0], formatter_class=argparse.RawDescriptionHelpFormatter,
                                 epilog=__doc__.split("\n\n", 1)[1])
    sub = ap.add_subparsers(dest="cmd", required=True)

    def common(p, size=True):
        if size:
            p.add_argument("--size", type=int, choices=(1, 2, 4), default=1)
        p.add_argument("--range", default="", help="START:END, hex guest virtual addresses")
        p.add_argument("--max", type=int, default=60)

    p = sub.add_parser("diff")
    p.add_argument("--on", nargs="+", required=True)
    p.add_argument("--off", nargs="+", required=True)
    g = p.add_mutually_exclusive_group()
    g.add_argument("--changed", action="store_true")
    g.add_argument("--unchanged", action="store_true")
    common(p)
    p = sub.add_parser("bits")
    p.add_argument("snaps", nargs="+")
    common(p)
    p = sub.add_parser("find")
    g = p.add_mutually_exclusive_group(required=True)
    for k in ("u8", "u16", "u32", "f32", "utf16", "ascii"):
        g.add_argument("--" + k, dest="kind", action="store_const", const=k)
    p.add_argument("value")
    p.add_argument("snap")
    p.add_argument("--tol", type=float, default=0.01)
    common(p, size=False)
    p = sub.add_parser("inspect")
    p.add_argument("snap")
    p.add_argument("--team", type=int, choices=(0, 1))
    sub.add_parser("test")
    a = ap.parse_args(argv)

    if a.cmd == "test":
        return self_test()
    if a.cmd == "inspect":
        print(cmd_inspect(Snap(a.snap), teams=(a.team,) if a.team is not None else (0, 1)))
        return 0
    rng = parse_range(a.range)
    w = 2 * a.size if hasattr(a, "size") else 2
    if a.cmd == "diff":
        mode = "changed" if a.changed else "unchanged" if a.unchanged else None
        res = cmd_diff([Snap(x) for x in a.on], [Snap(x) for x in a.off], a.size, rng, mode)
        print("%d addresses (size %d)" % (len(res), a.size))
        for va, v, ov in res[:a.max]:
            print("%08X  on %0*X  off %s" % (va, w, v, " ".join("%0*X" % (w, x) for x in ov)))
    elif a.cmd == "bits":
        res = cmd_bits([Snap(x) for x in a.snaps], a.size, rng)
        print("%d addresses (size %d)" % (len(res), a.size))
        for va, seq in res[:a.max]:
            print("%08X  %s" % (va, " ".join("%0*X" % (w, x) for x in seq)))
    elif a.cmd == "find":
        res = cmd_find(Snap(a.snap), a.kind, a.value, rng, a.tol, limit=max(a.max, 1))
        print("%d hits" % len(res))
        for va in res[:a.max]:
            print("%08X" % va)
    return 0


if __name__ == "__main__":
    sys.exit(main())
