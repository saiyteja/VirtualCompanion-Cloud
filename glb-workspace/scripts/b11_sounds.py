"""Four sounds for the toys, made from formulas.   b11_sounds.py OUT_DIR
  bounce (the ball hits something), blow (one long breath), blip (a soap bubble goes), burst (the balloon goes)"""
import sys, os, math, wave, subprocess
import numpy as np
SR = 44100; rng = np.random.default_rng(47); out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def env(n, a, r): t = np.arange(n) / SR; d = n / SR; return np.clip(t / a, 0, 1) * np.clip((d - t) / r, 0, 1)
def band(n, lo, hi): f = np.fft.rfftfreq(n, 1 / SR); x = np.fft.irfft(np.fft.rfft(rng.normal(0, 1, n)) * np.exp(-((np.log(f + 1) - math.log((lo * hi) ** .5)) / (math.log(hi / lo) / 2)) ** 2), n); return x / np.abs(x).max()
def sweep(f): return np.sin(2 * math.pi * np.cumsum(f) / SR)
def bounce(): n = int(.26 * SR); t = np.arange(n) / SR; return sweep(150 + 190 * np.exp(-t * 34)) * np.exp(-t * 17) * np.clip(t / .002, 0, 1) + .35 * sweep(420 + 260 * np.exp(-t * 40)) * np.exp(-t * 38) + .16 * band(n, 500, 2400) * np.exp(-t * 90)
def blow(): n = int(.52 * SR); t = np.arange(n) / SR; u = t / .52; return band(n, 700, 3000) * env(n, .07, .22) * (.75 + .25 * u) + .20 * band(n, 2500, 7000) * env(n, .10, .20)
def blip(): n = int(.15 * SR); t = np.arange(n) / SR; return sweep(760 + 1500 * (t / .15) ** .6) * np.exp(-t * 30) * np.clip(t / .002, 0, 1) + .12 * band(n, 3000, 9000) * np.exp(-t * 130)
def burst(): n = int(.34 * SR); t = np.arange(n) / SR; return band(n, 300, 7000) * np.exp(-t * 34) * np.clip(t / .0008, 0, 1) * 1.1 + .8 * sweep(95 + 320 * np.exp(-t * 45)) * np.exp(-t * 20) + .10 * band(n, 900, 3500) * np.exp(-t * 11)
for name, s, fade in (('bounce', bounce(), .03), ('blow', blow(), .03), ('blip', blip(), .015), ('burst', burst(), .05)):
    k = int(fade * SR); s[-k:] *= np.linspace(1, 0, k); s = np.tanh(s / np.abs(s).max() * 1.05) * .88; f = f'{out}/{name}.wav'; q = wave.open(f, 'wb'); q.setnchannels(1); q.setsampwidth(2); q.setframerate(SR); q.writeframes((s * 32000).astype('<i2').tobytes()); q.close(); subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f, '-c:a', 'libvorbis', '-q:a', '3', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', f'{out}/{name}.ogg'], check=True); os.remove(f)
