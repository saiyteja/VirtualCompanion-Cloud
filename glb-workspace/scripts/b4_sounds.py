"""Two sounds for the small everyday moves, made from formulas.   b4_sounds.py OUT_DIR"""
import sys, os, math, wave, subprocess
import numpy as np
SR = 44100; rng = np.random.default_rng(11); out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def env(n, a, r): t = np.arange(n) / SR; d = n / SR; return np.clip(t / a, 0, 1) * np.clip((d - t) / r, 0, 1)
def band(d, lo, hi, decay=0., a=.006, r=.03): n = int(d * SR); f = np.fft.rfftfreq(n, 1 / SR); x = np.fft.irfft(np.fft.rfft(rng.normal(0, 1, n)) * np.exp(-((np.log(f + 1) - math.log((lo * hi) ** .5)) / (math.log(hi / lo) / 2)) ** 2), n); return x / np.abs(x).max() * np.exp(-np.arange(n) / SR * decay) * env(n, a, r)
def voice(notes, h=(1, .30, .10), vib=.008): T = notes[-1][0]; n = int(T * SR); t = np.arange(n) / SR; f = np.interp(t, *zip(*notes)) * (1 + vib * np.sin(2 * math.pi * 6 * t)); p = 2 * math.pi * np.cumsum(f) / SR; return sum(k * np.sin((i + 1) * p) for i, k in enumerate(h)) * env(n, .06, .14)
def seq(*p):
    o = np.zeros(max(int(a * SR) + len(s) for a, s in p))
    for a, s in p: i = int(a * SR); o[i:i + len(s)] += s
    return o
S = dict(scratch=seq((0, band(.085, 1500, 6500, 14)), (.105, band(.080, 1900, 7500, 16) * .75)),      # there and back, one turn of the scratching hand
         stretch=voice([(0, 400), (.30, 520), (.75, 610), (.95, 600), (1.25, 430), (1.45, 360)]) * np.linspace(1, .6, int(1.45 * SR)))
for n, s in S.items():
    s = np.tanh(s / np.abs(s).max() * 1.05) * .88; f = f'{out}/{n}.wav'; q = wave.open(f, 'wb'); q.setnchannels(1); q.setsampwidth(2); q.setframerate(SR); q.writeframes((s * 32000).astype('<i2').tobytes()); q.close(); subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f, '-c:a', 'libvorbis', '-q:a', '3', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', f'{out}/{n}.ogg'], check=True); os.remove(f)
