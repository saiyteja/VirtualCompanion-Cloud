"""More short sounds for the app, made from formulas (the first seven come from b2_sounds.py).   b3_sounds.py OUT_DIR"""
import sys, os, math, wave, subprocess
import numpy as np
SR = 44100; rng = np.random.default_rng(8); out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def env(n, a, r): t = np.arange(n) / SR; d = n / SR; return np.clip(t / a, 0, 1) * np.clip((d - t) / r, 0, 1)
def tone(f0, f1, d, decay=0., a=.004, r=.02, h=(1.,)): n = int(d * SR); t = np.arange(n) / SR; p = 2 * math.pi * np.cumsum(f0 * (f1 / f0) ** (t / d)) / SR; return sum(k * np.sin((i + 1) * p) for i, k in enumerate(h)) * np.exp(-t * decay) * env(n, a, r)
def band(d, lo, hi, decay=0., a=.004, r=.02): n = int(d * SR); f = np.fft.rfftfreq(n, 1 / SR); x = np.fft.irfft(np.fft.rfft(rng.normal(0, 1, n)) * np.exp(-((np.log(f + 1) - math.log((lo * hi) ** .5)) / (math.log(hi / lo) / 2)) ** 2), n); return x / np.abs(x).max() * np.exp(-np.arange(n) / SR * decay) * env(n, a, r)
def seq(*p):
    o = np.zeros(max(int(a * SR) + len(s) for a, s in p))
    for a, s in p: i = int(a * SR); o[i:i + len(s)] += s
    return o
def voice(notes, h=(1, .35, .12), vib=0.):      # small soft hum along (time, pitch) points
    T = notes[-1][0]; n = int(T * SR); t = np.arange(n) / SR; f = np.interp(t, *zip(*notes)) * (1 + vib * np.sin(2 * math.pi * 6 * t)); p = 2 * math.pi * np.cumsum(f) / SR; return sum(k * np.sin((i + 1) * p) for i, k in enumerate(h)) * env(n, .03, .08)
bell = lambda f, d=.5: tone(f, f, d, 7, h=(1, .25, .10)); w = band(.42, 300, 1800, 0, .16, .22)
S = dict(land=seq((0, tone(150, 62, .20, 20)), (0, band(.12, 150, 900, 30) * .4)), hello=voice([(0, 520), (.07, 560), (.16, 820), (.20, 860)]), tap=tone(1150, 900, .05, 60), pop=tone(380, 980, .075, 18), munch=seq((0, band(.09, 700, 4200, 34)), (.045, band(.08, 900, 5000, 40) * .8), (0, tone(210, 120, .10, 30) * .5)), chew=seq((0, band(.07, 400, 2000, 40)), (0, tone(180, 130, .07, 35) * .5)),
         yum=voice([(0, 430), (.14, 520), (.30, 470), (.48, 640), (.62, 600)], vib=.012), whoosh=w * np.sin(np.linspace(0, math.pi, len(w))) ** .8, tada=seq((0, bell(523.25)), (.09, bell(659.25)), (.18, bell(783.99)), (.27, bell(1046.5, .75) * 1.1)), yawn=voice([(0, 420), (.35, 610), (.65, 640), (1.05, 420), (1.35, 300)], (1, .2, .05), .006) * np.r_[np.linspace(.5, 1, int(.6 * SR)), np.linspace(1, .5, int(1.35 * SR) - int(.6 * SR))], snore=np.r_[band(.75, 160, 700, 0, .35, .3), np.zeros(int(.25 * SR)), band(.8, 260, 1100, 0, .25, .5) * .5])
for n, s in S.items():
    s = np.tanh(s / np.abs(s).max() * 1.05) * .88; f = f'{out}/{n}.wav'; q = wave.open(f, 'wb'); q.setnchannels(1); q.setsampwidth(2); q.setframerate(SR); q.writeframes((s * 32000).astype('<i2').tobytes()); q.close(); subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f, '-c:a', 'libvorbis', '-q:a', '3', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', f'{out}/{n}.ogg'], check=True); os.remove(f)
