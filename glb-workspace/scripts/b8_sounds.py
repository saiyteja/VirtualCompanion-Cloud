"""Three sounds for being touched, made from formulas.   b8_sounds.py OUT_DIR
  purr (repeats without a gap every 1.6 s), laugh (being tickled), huff (too many taps)"""
import sys, os, math, wave, subprocess
import numpy as np
SR = 44100; rng = np.random.default_rng(23); out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def env(n, a, r): t = np.arange(n) / SR; d = n / SR; return np.clip(t / a, 0, 1) * np.clip((d - t) / r, 0, 1)
def band(n, lo, hi): f = np.fft.rfftfreq(n, 1 / SR); x = np.fft.irfft(np.fft.rfft(rng.normal(0, 1, n)) * np.exp(-((np.log(f + 1) - math.log((lo * hi) ** .5)) / (math.log(hi / lo) / 2)) ** 2), n); return x / np.abs(x).max()
def purr():
    n = int(1.6 * SR); t = np.arange(n) / SR; beat = 25.; k = (t * beat) % 1; pulse = np.exp(-k * 5.5) * np.clip(k / .06, 0, 1); hum = sum(a * np.sin(2 * math.pi * 1.25 * round(f / 1.25) * t) for f, a in ((150, .55), (225, .40), (300, .28), (450, .12))); breath = .55 + .45 * np.sin(2 * math.pi * t / 1.6 - math.pi / 2)
    return (hum * (.25 + .75 * pulse) + band(n, 250, 1100) * .35 * pulse) * (.35 + .65 * breath)      # whole turns of every wave, so the end meets the beginning
def ha(f0, d=.105):
    n = int(d * SR); t = np.arange(n) / SR; f = f0 * (1.10 - .22 * t / d); p = 2 * math.pi * np.cumsum(f) / SR; v = np.sin(p) + .42 * np.sin(2 * p) + .20 * np.sin(3 * p); return (v + band(n, 900, 4200) * .30 * np.exp(-t * 40)) * env(n, .010, .055)
def laugh():
    o = np.zeros(int(1.02 * SR)); at = 0.
    for k, f in enumerate((640, 780, 730, 860, 770, 700, 640)): s = ha(f) * (.75 + .25 * math.sin(k * 1.9)); i = int(at * SR); o[i:i + len(s)] += s; at += .132 + .006 * k
    return o
def huff():
    n = int(.42 * SR); t = np.arange(n) / SR; f = np.interp(t, (0, .10, .42), (330, 390, 205)); p = 2 * math.pi * np.cumsum(f) / SR; return (np.sin(p) + .5 * np.sin(2 * p) + .25 * np.sin(3 * p)) * env(n, .025, .20) * .8 + band(n, 700, 3600) * .5 * np.exp(-((t - .06) / .05) ** 2)
for name, s, fade in (('purr', purr(), 0.), ('laugh', laugh(), .02), ('huff', huff(), .03)):
    s = np.tanh(s / np.abs(s).max() * 1.05) * .88; f = f'{out}/{name}.wav'; q = wave.open(f, 'wb'); q.setnchannels(1); q.setsampwidth(2); q.setframerate(SR); q.writeframes((s * 32000).astype('<i2').tobytes()); q.close(); subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f, '-c:a', 'libvorbis', '-q:a', '3', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', f'{out}/{name}.ogg'], check=True); os.remove(f)
