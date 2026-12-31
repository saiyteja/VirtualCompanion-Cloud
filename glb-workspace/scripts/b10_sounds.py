"""Two sounds for the battery of the phone, made from formulas.   b10_sounds.py OUT_DIR
  power (the cable is in: rises for 0.65 s, then a bright chime), sigh (breathes out)"""
import sys, os, math, wave, subprocess
import numpy as np
SR = 44100; rng = np.random.default_rng(31); out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def env(n, a, r): t = np.arange(n) / SR; d = n / SR; return np.clip(t / a, 0, 1) * np.clip((d - t) / r, 0, 1)
def band(n, lo, hi): f = np.fft.rfftfreq(n, 1 / SR); x = np.fft.irfft(np.fft.rfft(rng.normal(0, 1, n)) * np.exp(-((np.log(f + 1) - math.log((lo * hi) ** .5)) / (math.log(hi / lo) / 2)) ** 2), n); return x / np.abs(x).max()
def tone(f): p = 2 * math.pi * np.cumsum(f) / SR; return np.sin(p) + .30 * np.sin(2 * p) + .10 * np.sin(3 * p)
def power():
    o = np.zeros(int(1.45 * SR)); n = int(.66 * SR); t = np.arange(n) / SR; u = t / .66; f = 210 * 2 ** (1.75 * u ** 1.3) * (1 + .012 * np.sin(2 * math.pi * 17 * t)); o[:n] += tone(f) * (.25 + .75 * u) * env(n, .03, .05) * .55
    for i, (at, f0) in enumerate(((.64, 784.), (.72, 1175.), (.80, 1568.))):
        i0 = int(at * SR); m = len(o) - i0; q = np.arange(m) / SR; o[i0:] += (np.sin(2 * math.pi * f0 * q) + .35 * np.sin(2 * math.pi * 2 * f0 * q) * np.exp(-q * 9)) * np.exp(-q * 6.5) * np.clip(q / .004, 0, 1) * .6
    return o
def sigh(): n = int(.80 * SR); t = np.arange(n) / SR; f = np.interp(t, (0, .14, .80), (430, 470, 250)); return tone(f) * env(n, .10, .45) * .55 + band(n, 600, 2600) * .30 * env(n, .12, .5)
for name, s, fade in (('power', power(), .05), ('sigh', sigh(), .03)):
    k = int(fade * SR); s[-k:] *= np.linspace(1, 0, k); s = np.tanh(s / np.abs(s).max() * 1.05) * .88; f = f'{out}/{name}.wav'; q = wave.open(f, 'wb'); q.setnchannels(1); q.setsampwidth(2); q.setframerate(SR); q.writeframes((s * 32000).astype('<i2').tobytes()); q.close(); subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f, '-c:a', 'libvorbis', '-q:a', '3', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', f'{out}/{name}.ogg'], check=True); os.remove(f)
