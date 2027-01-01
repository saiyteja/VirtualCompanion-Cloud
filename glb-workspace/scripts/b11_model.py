"""Blue monkey, stage B11: toys to hold, made from formulas: a beach ball, a balloon and a wand for soap bubbles.
Each is one piece that the clips move; size 0 = not to be seen. The same shapes are the pictures of the flying toys."""
import math
import numpy as np
from b1_monkey import A, unit, lin
from b6_model import turned
PIECES = ('ball', 'balloon', 'wand'); BALL_R, BALLOON_R, RING_R = .125, .165, .050; LEAN = (62, 16); RING = A(0, 0, .175)      # middle of the ring, seen from the hand
def grid(P, N, nu, nv):
    """patch of nu x nv points -> v, n, f"""
    i = (np.arange(nu - 1)[:, None] * nv + np.arange(nv - 1)[None]).ravel(); return P.reshape(-1, 3), unit(N.reshape(-1, 3)), np.r_[np.c_[i, i + 1, i + nv + 1], np.c_[i, i + nv + 1, i + nv]]
class Mesh:
    def __init__(s): s.v, s.n, s.c, s.f, s.k = [], [], [], [], 0
    def add(s, v, n, f, c, gain=.86): s.v.append(v); s.n.append(n); s.c.append(np.tile(lin(c), (len(v), 1)) * gain); s.f.append(turned(f, v, n) + s.k); s.k += len(v)
    def out(s, name): return name, np.vstack(s.v), np.vstack(s.n), np.vstack(s.c), np.vstack(s.f)
def ball():
    m = Mesh(); nu, nv = 15, 7; cap = .30
    for k, c in enumerate(('ff4d5e', 'fbfbf7', 'ffc928', 'fbfbf7', '2f8df5', 'fbfbf7')):
        th = np.linspace(cap, math.pi - cap, nu)[:, None]; ph = np.linspace(k, k + 1, nv)[None] * math.pi / 3; d = np.stack([np.sin(th) * np.cos(ph), np.sin(th) * np.sin(ph), np.cos(th) + 0 * ph], -1); m.add(*grid(d * BALL_R, d, nu, nv), c)
    for s in (1, -1):
        th = np.linspace(1e-3, cap, 4)[:, None]; ph = np.linspace(0, 2 * math.pi, 25)[None]; d = np.stack([np.sin(th) * np.cos(ph), np.sin(th) * np.sin(ph), s * np.cos(th) + 0 * ph], -1); m.add(*grid(d * BALL_R * 1.004, d, 4, 25), 'ff4d5e' if s > 0 else '2f8df5')
    name, v, n, c, f = m.out('ball'); R = tilt(*LEAN); return name, v @ R.T, n @ R.T, c, f
def tilt(a, b): a, b = math.radians(a), math.radians(b); return np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]]) @ np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
def balloon():
    """middle of the round part at 0; it is tied at the bottom"""
    m = Mesh(); nu, nv = 24, 30; th = np.linspace(1e-3, math.pi - 1e-3, nu)[:, None]; ph = np.linspace(0, 2 * math.pi, nv)[None]; z = np.cos(th); w = np.sin(th) * (1 - .10 * np.clip(-z, 0, 1) ** 1.5); z = z * np.where(z < 0, 1.22, 1.06)
    P = np.stack([w * np.cos(ph), w * np.sin(ph), z + 0 * ph], -1) * BALLOON_R; du, dv = np.gradient(P, axis=0), np.gradient(P, axis=1); N = np.cross(du, dv); N = N * np.sign((N * P).sum(-1, keepdims=True) + 1e-12); N[0], N[-1] = A(0, 0, 1), A(0, 0, -1); m.add(*grid(P, N, nu, nv), 'ff5470')
    u = np.linspace(0, 1, 5)[:, None]; r = .008 + .020 * u ** 1.3; P = np.stack([r * np.cos(ph), r * np.sin(ph), -1.20 * BALLOON_R - .030 * u + 0 * ph], -1); N = np.stack([np.cos(ph) + 0 * u, np.sin(ph) + 0 * u, .5 + 0 * ph * u], -1); m.add(*grid(P, N, 5, nv), 'e23c5b'); m.add(*grid(P * A(.96, .96, 1), -N, 5, nv), 'c22f4c')
    # the window that shines on every balloon in a picture book
    a = np.linspace(0, 2 * math.pi, 21)[None]; q = np.linspace(0, 1, 4)[:, None]; x, zz = -.34 + .13 * q * np.cos(a), .46 + .21 * q * np.sin(a); x, zz = x + .35 * (zz - .46), zz; y = -np.sqrt(np.clip(1 - x * x - (zz / 1.06) ** 2, 0, 1)); d = np.stack([x, y, zz], -1); m.add(*grid(d * BALLOON_R * 1.012, d, 4, 21), 'ffe3e8'); return m.out('balloon')
def wand():
    """held at 0, the ring is at RING"""
    m = Mesh(); nu, nv = 36, 10; a = np.linspace(0, 2 * math.pi, nu)[:, None]; b = np.linspace(0, 2 * math.pi, nv)[None]; d = np.stack([np.cos(a) * np.cos(b), np.sin(b) + 0 * a, np.sin(a) * np.cos(b)], -1); c = np.stack([np.cos(a), 0 * a, np.sin(a)], -1); m.add(*grid(c * RING_R + d * .0105 + RING, d, nu, nv), '8a5cf6')
    z = np.linspace(-.045, RING[2] - RING_R, 6)[:, None]; r = .0105; P = np.stack([r * np.cos(b) + 0 * z, r * np.sin(b) + 0 * z, z + 0 * b], -1); m.add(*grid(P, np.stack([np.cos(b) + 0 * z, np.sin(b) + 0 * z, 0 * b * z], -1), 6, nv), 'a98bff')
    th = np.linspace(1e-3, math.pi - 1e-3, 8)[:, None]; d = np.stack([np.sin(th) * np.cos(b), np.sin(th) * np.sin(b), np.cos(th) + 0 * b], -1); m.add(*grid(d * .018 + A(0, 0, -.045), d, 8, nv), '8a5cf6'); return m.out('wand')
def pieces(): return [ball(), balloon(), wand()]
