#!/usr/bin/env python3
"""Synthesize PuzzlePop's sound effects (standard library only).

Usage: python3 -I tools/make_sounds.py [output-dir]   (default: app/src/main/res/raw)

Writes 44.1 kHz 16-bit WAVs, mono unless noted, normalised to a -6 dBFS peak unless [main] says otherwise:
  snap.wav    90 ms soft "pop" (a piece locks into place)
  join.wav    70 ms soft click (two pieces join)
  finish.wav  2.7 s stereo music box running up to a warm chord (puzzle complete, "Simple" celebration)
  fanfare.wav 5.4 s stereo brass fanfare (puzzle complete, "Big party" celebration): a drum roll and bells
              racing up, "ta-ta-ta TAA, TA ta-ta TAAAA", soft far-off fireworks over applause, then
              "ta-ta-ta TA!" and a last sprinkle of bells.
  tray.wav    50 ms soft, low click (a piece goes into the tray), quieter than the others
  land.wav    80 ms muffled "tup" (a piece is put down without fitting), the quietest of all
  hint.wav    0.5 s soft two-note chime (the helper shows a piece and its spot)
  splash.wav  0.35 s soft watery "bloop", three quick rising bubbles (draw mode's paint bucket), -10 dBFS
The two finish sounds' times are mirrored in app/.../play/Celebration.kt, so the show stays in step. Keep each
under 1 MB of samples (5.9 s of stereo): Android's SoundPool cuts longer ones off.
The output is deterministic, so re-running produces identical files.
"""
import math
import random
import struct
import sys
import wave
from pathlib import Path

RATE = 44100
PEAK = 10 ** (-6 / 20)  # -6 dBFS


def samples(duration_s):
    return range(int(RATE * duration_s))


def fade_edges(buf, fade_in_s=0.002, fade_out_s=0.006):
    """Short linear fades so no sound starts or ends with a click."""
    n = len(buf)
    fi = max(1, int(RATE * fade_in_s))
    fo = max(1, int(RATE * fade_out_s))
    for i in range(min(fi, n)):
        buf[i] *= i / fi
    for i in range(min(fo, n)):
        buf[n - 1 - i] *= i / fo
    return buf


def pop():
    """A bubbly pop: a sine whose pitch drops quickly from 880 Hz to 330 Hz, decaying fast."""
    dur = 0.090
    buf = []
    phase = 0.0
    for i in samples(dur):
        t = i / RATE
        f = 330 + 550 * math.exp(-t / 0.018)
        phase += 2 * math.pi * f / RATE
        env = math.exp(-t / 0.028)
        buf.append(env * (math.sin(phase) + 0.25 * math.sin(2 * phase)))
    return fade_edges(buf)


def click():
    """A gentle wooden tick: a short 1.3 kHz tone with a soft overtone and a very fast decay."""
    dur = 0.070
    buf = []
    for i in samples(dur):
        t = i / RATE
        env = math.exp(-t / 0.012)
        buf.append(env * (math.sin(2 * math.pi * 1300 * t) + 0.3 * math.sin(2 * math.pi * 2600 * t)))
    return fade_edges(buf)


def tray_click():
    """A soft, low tick, like a piece dropped into a felt-lined box: 700 Hz, very fast decay."""
    dur = 0.050
    buf = []
    for i in samples(dur):
        t = i / RATE
        env = math.exp(-t / 0.008)
        buf.append(env * (math.sin(2 * math.pi * 700 * t) + 0.2 * math.sin(2 * math.pi * 1400 * t)))
    return fade_edges(buf)


def tup():
    """A piece laid on felt: a low thud (260 falling to 150 Hz) with no overtones, so it never sounds like "wrong"."""
    buf = []
    phase = 0.0
    for i in samples(0.080):
        t = i / RATE
        phase += 2 * math.pi * (150 + 110 * math.exp(-t / 0.012)) / RATE
        buf.append(math.exp(-t / 0.018) * math.sin(phase))
    return fade_edges(buf)


# --- The finish sounds: a small stereo band with a room around it ----------------------------------
# Times in seconds. Keep in step with the constants at the top of app/.../play/Celebration.kt.
C4, E4, F4, G4, A4, B4 = 261.63, 329.63, 349.23, 392.00, 440.00, 493.88
C5, D5, E5, F5, G5 = 523.25, 587.33, 659.25, 698.46, 783.99
C6, D6, E6, G6, C7 = 1046.50, 1174.66, 1318.51, 1567.98, 2093.00

FANFARE_LEN = 5.4
ROLL_END = 0.50
# (start, duration, [melody, harmony..., bass]): ta-ta-ta TAA, TA ta-ta TAAAA ... ta-ta-ta TA! (C, F, G, C)
FANFARE = [
    (0.50, 0.09, [G4]), (0.62, 0.09, [G4]), (0.74, 0.09, [G4]),
    (0.90, 0.42, [C5, G4, E4, C4 / 2]),
    (1.38, 0.18, [F5, C5, A4, F4 / 2]), (1.62, 0.09, [G5, D5, B4, G4 / 2]), (1.74, 0.09, [G5, D5, B4, G4 / 2]),
    (1.90, 1.30, [C6, G5, E5, C5, C4 / 2]),
    (3.36, 0.09, [G4, D5]), (3.48, 0.09, [G4, D5]), (3.60, 0.09, [G4, D5]),
    (3.76, 0.34, [C6, G5, E5, C5, C4 / 2]),
]
BIG_HITS = [0.90, 1.90, 3.76]
# Bursts of the fireworks on screen; the ones on the big hits are carried by the drums and the cymbal.
FIREWORKS = [2.36, 2.76, 3.12, 3.76]

CHIME_LEN = 2.7
CHIME_RUN = [(0.00, C5), (0.13, E5), (0.26, G5), (0.39, C6)]
CHIME_LAND = 0.56
CHIME_SPARKLES = [(0.92, G6), (1.06, E6), (1.20, C7), (1.46, G6), (1.60, C7)]


class Mix:
    """A dry stereo mix plus a mono send that [render] turns into the room's echo."""

    def __init__(self, dur):
        self.n = int(RATE * dur)
        self.left = [0.0] * self.n
        self.right = [0.0] * self.n
        self.send = [0.0] * self.n

    def add(self, start, buf, amp=1.0, pan=0.0, wet=0.25):
        """[pan] -1 (left) .. 1 (right), equal power."""
        a = (pan + 1) * math.pi / 4
        gl, gr, gw = amp * math.cos(a), amp * math.sin(a), amp * wet
        s0 = int(start * RATE)
        for i in range(min(len(buf), self.n - s0)):
            v = buf[i]
            self.left[s0 + i] += gl * v
            self.right[s0 + i] += gr * v
            self.send[s0 + i] += gw * v

    def render(self, fade_out_s, drive=1.0):
        """Adds the room, then rounds the loudest peaks off softly instead of letting them stick out."""
        chans = []
        for dry, spread in ((self.left, 0), (self.right, 23)):
            wet = room(self.send, spread)
            chans.append(rumble_cut([d + w for d, w in zip(dry, wet)]))
        peak = max(max(abs(v) for v in c) for c in chans) or 1.0
        return [fade_edges([math.tanh(drive * v / peak) for v in c], fade_out_s=fade_out_s) for c in chans]


def rumble_cut(buf, cut=110):
    """Takes out what a tablet's speaker can't play anyway, which would only push the rest down."""
    g = math.exp(-2 * math.pi * cut / RATE)
    for _ in range(2):
        x1 = y = 0.0
        for i, x in enumerate(buf):
            y = g * (y + x - x1)
            x1 = x
            buf[i] = y
    return buf


def room(send, spread):
    """A small hall (Schroeder/Freeverb style): damped echoes in parallel, smeared by all-pass filters."""
    n = len(send)
    out = [0.0] * n
    for size in (1116, 1277, 1422, 1617):
        size += spread
        line = [0.0] * size
        low = 0.0
        k = 0
        for i in range(n):
            y = line[k]
            low = y * 0.65 + low * 0.35
            line[k] = send[i] + low * 0.80
            out[i] += y * 0.25
            k = k + 1 if k + 1 < size else 0
    for size in (556, 341, 225):
        size += spread
        line = [0.0] * size
        k = 0
        for i in range(n):
            y = line[k]
            x = out[i]
            line[k] = x + y * 0.5
            out[i] = y - x * 0.5
            k = k + 1 if k + 1 < size else 0
    return out


def brass(dur, f0, rng):
    """A horn section playing one note: three slightly mistuned saws through a filter that opens with the
    breath, which is what makes brass sound warm when soft and bright when loud. Vibrato on long notes."""
    n = int((dur + 0.14) * RATE)
    buf = [0.0] * n
    step = f0 / RATE
    voices = [[rng.random(), d] for d in (0.9962, 1.0, 1.0041)]
    s1 = s2 = 0.0
    for i in range(n):
        t = i / RATE
        env = (1 - math.exp(-t / 0.016)) * (0.78 + 0.35 * math.exp(-t / 0.09))
        if dur > 0.3:
            env *= 0.88 + 0.22 * min(1.0, t / dur)
        if t > dur:
            env *= math.exp(-(t - dur) / 0.035)
        vib = 0.005 * min(1.0, max(0.0, (t - 0.25) / 0.35)) * math.sin(2 * math.pi * 5.4 * t)
        inc = step * (1 - 0.03 * math.exp(-t / 0.016)) * (1 + vib)
        v = 0.0
        for o in voices:
            dp = inc * o[1]
            ph = o[0] + dp
            if ph >= 1:
                ph -= 1
            o[0] = ph
            saw = 2 * ph - 1
            # Round the saw's jump off (PolyBLEP), so high notes don't whistle with false tones.
            if ph < dp:
                x = ph / dp
                saw -= x + x - x * x - 1
            elif ph > 1 - dp:
                x = (ph - 1) / dp
                saw -= x * x + x + x + 1
            v += saw
        # Two gentle low-pass stages; the cutoff follows the loudness.
        cut = min(9000.0, 500 + f0 * 1.2 + 4200 * env * env)
        g = 1 - math.exp(-2 * math.pi * cut / RATE)
        s1 += g * (v - s1)
        s2 += g * (s1 - s2)
        buf[i] = env * s2 / 3
    return fade_edges(buf, 0.001, 0.02)


def bell(f, decay):
    """A glockenspiel / music-box note: a pure tone with a few quickly fading metallic overtones."""
    n = int(min(5 * decay, 2.4) * RATE)
    buf = [0.0] * n
    for ratio, amp, d in ((1.0, 1.0, 1.0), (2.0, 0.18, 0.6), (2.756, 0.28, 0.3), (5.404, 0.12, 0.12)):
        if f * ratio > 16000:
            continue
        w = 2 * math.pi * f * ratio / RATE
        for i in range(n):
            t = i / RATE
            buf[i] += amp * math.exp(-t / (decay * d)) * math.sin(w * i)
    for i in range(min(n, int(0.002 * RATE))):
        buf[i] *= i / (0.002 * RATE)
    return fade_edges(buf, 0.001, 0.05)


def pad(freqs, dur, rise):
    """A soft, slowly swelling chord under the bells."""
    n = int(dur * RATE)
    buf = [0.0] * n
    for f in freqs:
        for detune in (0.998, 1.002):
            w = 2 * math.pi * f * detune / RATE
            for i in range(n):
                buf[i] += math.sin(w * i) + 0.25 * math.sin(2 * w * i) + 0.1 * math.sin(3 * w * i)
    for i in range(n):
        t = i / RATE
        buf[i] *= min(1.0, t / rise) * min(1.0, (dur - t) / (dur * 0.6)) / (2 * len(freqs))
    return buf


def timpani(f0=C4 / 2):
    """A kettle drum, with enough of its upper tones that small tablet speakers can play it."""
    n = int(1.0 * RATE)
    buf = [0.0] * n
    phase = 0.0
    for i in range(n):
        t = i / RATE
        phase += 2 * math.pi * f0 * (1 + 0.10 * math.exp(-t / 0.03)) / RATE
        env = min(1.0, t / 0.002) * math.exp(-t / 0.26)
        buf[i] = env * (math.sin(phase) + 0.6 * math.sin(1.5 * phase) + 0.45 * math.sin(2 * phase) + 0.3 * math.exp(-t / 0.06) * math.sin(3.6 * phase))
    return buf


def snare_roll(rng, dur):
    """A soft roll that swells: overlapping brushed strokes."""
    buf = [0.0] * int((dur + 0.08) * RATE)
    k = 0
    while k / 26 < dur:
        gain = 0.12 + 0.88 * (k / 26 / dur) ** 2
        s0 = int(k / 26 * RATE)
        low = 0.0
        for i in range(int(0.06 * RATE)):
            t = i / RATE
            noise = rng.random() * 2 - 1
            low += 0.35 * (noise - low)
            if s0 + i < len(buf):
                buf[s0 + i] += gain * min(1.0, t / 0.002) * math.exp(-t / 0.018) * (0.6 * noise + 0.8 * low)
        k += 1
    return buf


def cymbal(rng, decay):
    n = int(min(4 * decay, 2.2) * RATE)
    buf = [0.0] * n
    prev = low = 0.0
    for i in range(n):
        t = i / RATE
        noise = rng.random() * 2 - 1
        hp = noise - prev
        prev = noise
        low += 0.55 * (hp - low)  # takes the harsh top off
        buf[i] = min(1.0, t / 0.003) * (0.5 * math.exp(-t / 0.07) + 0.5 * math.exp(-t / decay)) * low
    return fade_edges(buf, 0.001, 0.1)


def firework(rng):
    """A far-away firework: a soft round boom (never a bang) and then the crackle of its sparks."""
    n = int(0.95 * RATE)
    buf = [0.0] * n
    a = b = 0.0
    phase = 0.0
    for i in range(n):
        t = i / RATE
        noise = rng.random() * 2 - 1
        a += 0.075 * (noise - a)
        b += 0.075 * (a - b)
        phase += 2 * math.pi * (70 + 80 * math.exp(-t / 0.05)) / RATE
        buf[i] = min(1.0, t / 0.006) * (4.5 * b * math.exp(-t / 0.16) + 0.5 * math.sin(phase) * math.exp(-t / 0.11))
    for _ in range(34):
        s0 = int((0.12 + 0.62 * rng.random() ** 1.3) * RATE)
        amp = 0.16 * rng.random() * (1 - s0 / n)
        w = 2 * math.pi * (2600 + 2600 * rng.random()) / RATE
        for i in range(int(0.012 * RATE)):
            if s0 + i < n:
                buf[s0 + i] += amp * math.exp(-i / RATE / 0.0025) * math.sin(w * i)
    return fade_edges(buf, 0.001, 0.08)


def rocket(rng, dur=0.36):
    """The quiet rising whistle of a rocket before it bursts."""
    n = int(dur * RATE)
    buf = [0.0] * n
    phase = 0.0
    for i in range(n):
        x = i / n
        phase += 2 * math.pi * (620 + 1000 * x) * (1 + 0.012 * math.sin(2 * math.pi * 22 * i / RATE)) / RATE
        buf[i] = math.sin(math.pi * x) ** 1.5 * (math.sin(phase) + 0.12 * (rng.random() * 2 - 1))
    return buf


def applause(mix, rng, start, end, amp):
    """A small, happy audience: a few dozen people, each clapping at their own pace from their own seat."""
    for _ in range(22):
        pan = rng.random() * 1.6 - 0.8
        f = 900 + 1300 * rng.random()
        every = 0.17 + 0.09 * rng.random()
        level = 0.5 + 0.5 * rng.random()
        t = start + 0.5 * rng.random()
        while t < end:
            x = (t - start) / (end - start)
            swell = min(1.0, x / 0.25) * min(1.0, (1 - x) / 0.45)
            n = int(0.030 * RATE)
            clap = [0.0] * n
            y1 = y2 = 0.0
            r = 0.955
            c = 2 * r * math.cos(2 * math.pi * f / RATE)
            for i in range(n):
                noise = (rng.random() * 2 - 1) * math.exp(-i / RATE / 0.004)
                y = noise + c * y1 - r * r * y2
                y2, y1 = y1, y
                clap[i] = 0.12 * y
            mix.add(t, fade_edges(clap, 0.0005, 0.008), amp * level * swell, pan, wet=0.5)
            t += every * (0.92 + 0.16 * rng.random())


def fanfare():
    rng = random.Random(7)  # deterministic
    mix = Mix(FANFARE_LEN)
    # The run-up: a soft drum roll and a glockenspiel racing up the scale while light sweeps over the picture.
    mix.add(0, snare_roll(rng, ROLL_END), 0.30, 0.15)
    scale = [C5, D5, E5, G5, C6, D6, E6, G6, C7]
    for k, f in enumerate(scale):
        mix.add(0.02 + k * 0.052, bell(f, 0.22), 0.10 + 0.012 * k, -0.6 + 1.2 * k / len(scale), wet=0.5)
    # The band. The melody sits in the middle, the harmony spread out to both sides.
    pans = [0.0, -0.45, 0.45, -0.1, 0.25]
    for start, dur, freqs in FANFARE:
        for k, f in enumerate(freqs):
            low = f < 200
            mix.add(start, brass(dur, f, rng), (0.95 if len(freqs) == 1 else 0.72) if k == 0 else 0.34 if low else 0.48, 0.0 if low else pans[k], wet=0.28)
        if len(freqs) > 1:
            mix.add(start, bell(freqs[0] * (1 if freqs[0] > 1000 else 2), 0.35), 0.16, 0.3, wet=0.5)
    for t in BIG_HITS:
        mix.add(t, timpani(), 0.36, -0.15)
    for t, f in ((1.38, F4 / 2), (1.62, G4 / 2), (1.74, G4 / 2), (3.36, G4 / 2), (3.48, G4 / 2), (3.60, G4 / 2)):
        mix.add(t, timpani(f), 0.17, -0.15)
    mix.add(0.90, cymbal(rng, 0.25), 0.20, 0.35)
    mix.add(1.90, cymbal(rng, 0.60), 0.34, 0.35)
    mix.add(3.76, cymbal(rng, 0.75), 0.42, -0.2)
    # Bells tumbling over the long chord, and a last sprinkle as everything rings out.
    for k, f in enumerate([C6, E6, G6, C7, G6, E6, G6, C7]):
        mix.add(2.06 + k * 0.14, bell(f, 0.3), 0.13, -0.5 if k % 2 else 0.5, wet=0.5)
    for k, f in enumerate([C7, G6, E6, C7]):
        mix.add(4.16 + k * 0.13, bell(f, 0.4), 0.12 - 0.015 * k, 0.5 - 0.33 * k, wet=0.6)
    for k, t in enumerate(FIREWORKS):
        pan = [-0.5, 0.5, -0.2, 0.0][k]
        mix.add(t - 0.36, rocket(rng), 0.035, pan, wet=0.5)
        mix.add(t, firework(rng), 0.42, pan, wet=0.5)
    applause(mix, rng, 1.95, 5.2, 0.34)
    return mix.render(fade_out_s=0.45, drive=1.25)


def finish_chime():
    """The simple finish: a music box runs up to a warm chord, then a few sparkles float down on it."""
    mix = Mix(CHIME_LEN)
    for k, (t, f) in enumerate(CHIME_RUN):
        mix.add(t, bell(f, 0.30), 0.40 + 0.04 * k, -0.45 + 0.3 * k, wet=0.45)
    for f, pan in ((C5, -0.4), (G5, 0.35), (E6, 0.0), (C6, 0.1)):
        mix.add(CHIME_LAND, bell(f, 0.62), 0.36, pan, wet=0.5)
    mix.add(CHIME_LAND - 0.12, pad([C4, E4, G4, C5], 2.1, 0.22), 0.55, 0.0, wet=0.4)
    for k, (t, f) in enumerate(CHIME_SPARKLES):
        mix.add(t, bell(f, 0.32), 0.15, 0.55 if k % 2 else -0.55, wet=0.6)
    return mix.render(fade_out_s=0.5)


def chime():
    """A soft two-note bell (E5 then B5, a rising fifth), gentle attack, the second note rings out."""
    dur = 0.55
    notes = [(0.00, 659.25, 0.12), (0.17, 987.77, 0.20)]
    n = int(RATE * dur)
    buf = [0.0] * n
    for start, f, decay in notes:
        s0 = int(start * RATE)
        for i in range(s0, n):
            t = (i - s0) / RATE
            env = min(1.0, t / 0.012) * math.exp(-t / decay)
            buf[i] += env * (math.sin(2 * math.pi * f * t) + 0.15 * math.sin(4 * math.pi * f * t))
    return fade_edges(buf, fade_out_s=0.04)


def splash():
    """A friendly watery "bloop": three quick bubbles, each a sine sliding upwards and dying fast."""
    n = int(RATE * 0.35)
    buf = [0.0] * n
    for start, f0, f1, decay, amp in ((0.000, 240, 620, 0.050, 1.0), (0.085, 360, 880, 0.038, 0.7), (0.160, 470, 1150, 0.032, 0.5)):
        s0 = int(start * RATE)
        phase = 0.0
        for i in range(s0, n):
            t = (i - s0) / RATE
            phase += 2 * math.pi * (f0 + (f1 - f0) * min(1.0, t / (2.2 * decay))) / RATE
            buf[i] += amp * min(1.0, t / 0.006) * math.exp(-t / decay) * math.sin(phase)
    return fade_edges(buf, fade_out_s=0.03)


def write(path, buf, peak_db=-6):
    """[buf] is one list of samples, or [left, right]."""
    chans = buf if isinstance(buf[0], list) else [buf]
    peak = max(max(abs(v) for v in c) for c in chans) or 1.0
    gain = 10 ** (peak_db / 20) / peak * 32767
    frames = b"".join(struct.pack("<h", int(round(v * gain))) for frame in zip(*chans) for v in frame)
    with wave.open(str(path), "wb") as w:
        w.setnchannels(len(chans))
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(frames)
    print(f"wrote {path} ({len(chans[0]) / RATE * 1000:.0f} ms, {len(frames) // 1024} KB)")


def main():
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parent.parent / "app/src/main/res/raw"
    out.mkdir(parents=True, exist_ok=True)
    write(out / "snap.wav", pop())
    write(out / "join.wav", click())
    write(out / "finish.wav", finish_chime())
    write(out / "fanfare.wav", fanfare(), peak_db=-8)  # as loud to the ear as the others
    write(out / "tray.wav", tray_click(), peak_db=-12)
    write(out / "land.wav", tup(), peak_db=-12)
    write(out / "hint.wav", chime())
    write(out / "splash.wav", splash(), peak_db=-10)


if __name__ == "__main__":
    main()
