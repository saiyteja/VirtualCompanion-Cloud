"""Simple sounds made from formulas (nothing copied from the reference video), placed at the real contact moments.  b1_sound.py OUT.wav"""
import sys, os, math, wave
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b1_moves as V
SR = 44100; mix = np.zeros(int(V.END * SR) + SR); rng = np.random.default_rng(3)
def put(t, s, g): i = int(t * SR); mix[i:i + len(s)] += s[:len(mix) - i] * g
def tone(f0, f1, d, decay, noise=0., soft=.004):
    n = int(d * SR); t = np.arange(n) / SR; f = f0 * (f1 / f0) ** (t / d); s = np.sin(2 * math.pi * np.cumsum(f) / SR); k = np.convolve(rng.normal(0, 1, n), np.ones(24) / 24, 'same') * 3; return (s * (1 - noise) + k * noise) * np.exp(-t * decay) * np.clip(t / soft, 0, 1)
T = np.arange(0, V.END, 1 / 240); half = lambda c: np.floor(c * 2)
w = [half((V.walk_x(t) - V.XE) / V.STRIDE + 40.5) for t in T if t < V.STOP]; steps = [T[i] for i in range(1, len(w)) if w[i] != w[i - 1]]
for i, t in enumerate(steps): put(t, tone(120 + 12 * (i % 2), 58, .16, 26, .18), .42)
c = [half(V.climb_c(t)) for t in T]; pulls = [T[i] for i in range(1, len(T)) if c[i] != c[i - 1] and T[i] > V.GRAB]
for i, t in enumerate(pulls): put(t, tone(330 + 40 * (i % 2), 210, .09, 45, .35), .20)
put(6.44, tone(260, 720, .22, 9), .16); put(V.GRAB, tone(200, 110, .12, 30, .3), .35)
for k in range(4): put(V.REST0 + .32 + k * .17, tone(820 + 60 * (k % 2), 980, .09, 28), .12)
put(V.BONK, tone(520, 300, .20, 20, .1), .50); put(V.SLIP, tone(500, 900, .20, 12), .14)
n = int((V.LAND - V.FALL) * SR); t = np.arange(n) / SR; put(V.FALL, np.sin(2 * math.pi * np.cumsum(1250 * (330 / 1250) ** (t / t[-1])) / SR) * np.clip(t * 12, 0, 1), .10)
put(V.LAND, tone(105, 34, .55, 9, .10, .002), 1.0); put(V.LAND, tone(300, 90, .20, 22, .75, .001), .55); put(V.LAND + .44, tone(110, 55, .22, 22, .15), .38)
for k in range(9): put(V.LAND + .55 + k * .15, tone(1500 + 220 * (k % 3), 1500 + 220 * (k % 3), .16, 24), .05)
put(V.RISE + .12, tone(300, 760, .20, 9), .14); put(V.WAVE, tone(660, 880, .14, 16), .13); put(V.WAVE + .16, tone(880, 1100, .18, 14), .13)
mix = np.tanh(mix[:int(V.END * SR)] * .9); f = wave.open(sys.argv[1], 'wb'); f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR); f.writeframes((mix * 32000).astype(np.int16).tobytes()); f.close(); print('steps', np.round(steps, 2), 'pulls', np.round(pulls, 2), 'loudest at', round(np.abs(mix).argmax() / SR, 2))
