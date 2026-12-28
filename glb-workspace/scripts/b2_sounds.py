"""Short sounds for the app, made from formulas.   b2_sounds.py OUT_DIR   (needs ffmpeg)"""
import sys, os, math, wave, subprocess
import numpy as np
SR = 44100; rng = np.random.default_rng(3); out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def tone(f0, f1, d, decay, noise=0., soft=.004):
    n = int(d * SR); t = np.arange(n) / SR; s = np.sin(2 * math.pi * np.cumsum(f0 * (f1 / f0) ** (t / d)) / SR); k = np.convolve(rng.normal(0, 1, n), np.ones(24) / 24, 'same') * 3; return (s * (1 - noise) + k * noise) * np.exp(-t * decay) * np.clip(t / soft, 0, 1) * np.clip((d - t) / .01, 0, 1)
def seq(*p): n = max(int(a * SR) + len(s) for a, s in p); o = np.zeros(n); [o.__setitem__(slice(int(a * SR), int(a * SR) + len(s)), o[int(a * SR):int(a * SR) + len(s)] + s) for a, s in p]; return o
t = np.arange(SR) / SR
S = dict(step=tone(125, 58, .16, 26, .18), grab=tone(340, 210, .09, 45, .35), jump=tone(260, 720, .22, 9), giggle=seq(*[(k * .15, tone(820 + 60 * (k % 2), 980, .09, 28)) for k in range(4)]), bonk=tone(520, 300, .20, 20, .1), whistle=np.sin(2 * math.pi * np.cumsum(1250 * (330 / 1250) ** t) / SR) * np.clip(t * 12, 0, 1) * np.clip((1 - t) * 20, 0, 1) * .7,
         thud=seq((0, tone(105, 34, .55, 9, .10, .002)), (0, tone(300, 90, .20, 22, .75, .001) * .55), (.44, tone(110, 55, .22, 22, .15) * .4)))
for n, s in S.items():
    s = np.tanh(s / np.abs(s).max() * 1.1) * .9; w = f'{out}/{n}.wav'; f = wave.open(w, 'wb'); f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR); f.writeframes((s * 32000).astype('<i2').tobytes()); f.close(); subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', w, '-c:a', 'libvorbis', '-q:a', '3', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', f'{out}/{n}.ogg'], check=True); os.remove(w)
