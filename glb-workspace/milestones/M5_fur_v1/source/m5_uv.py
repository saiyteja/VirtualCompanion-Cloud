"""Milestone 5: UV layout for the approved model. Adds UV coordinates only; positions, sliders and weights are never touched.
Every body region becomes one or two flat islands; the cuts run along hidden sides (behind the ears, under the tail, inside of arms and legs)."""
import numpy as np, heapq
import bpy, bmesh
def regions(X, Q, tag, cavity):
    """one name per face"""
    T = np.array([str(t).lstrip('J') for t in tag]); base = np.array([t.rstrip('-') for t in T]); left = X[Q].mean(1)[:, 0] > 0; fc = X[Q].mean(1); n = np.cross(X[Q[:, 2]] - X[Q[:, 0]], X[Q[:, 3]] - X[Q[:, 1]]); n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-12)
    rank = {k: i for i, k in enumerate(('head', 'torso', 'tail', 'arm', 'leg', 'ear', 'palm', 'foot', 'thumb', 'f0', 'f1', 'f2', 't0', 't1', 't2'))}; names = list(rank); r = np.array([rank[b] for b in base])[Q].max(1); g = np.array(names, object)[r]; out = np.empty(len(Q), object); hand = np.isin(g, ['palm', 'thumb', 'f0', 'f1', 'f2']); foot = np.isin(g, ['foot', 't0', 't1', 't2'])
    adj = {}; [adj.setdefault((min(a, b), max(a, b)), []).append(i) for i, q in enumerate(Q) for a, b in zip(q, np.roll(q, -1))]; nb = [[] for _ in Q]; [(nb[p[0]].append(p[1]), nb[p[1]].append(p[0])) for p in adj.values() if len(p) == 2]
    def halves(m, score):      # two sides, cleaned up so that no single faces stick out
        s = np.where(m, score, 0.); ix = np.nonzero(m)[0]
        for _ in range(12): t = s.copy(); t[ix] = [.4 * s[i] + .6 * np.mean([s[j] for j in nb[i] if m[j]] or [s[i]]) for i in ix]; s = t
        return s > 0
    for i in range(len(Q)): out[i] = g[i]
    m = g == 'head'; f = halves(m, .02 - fc[:, 1]); out[m & f], out[m & ~f] = 'head_front', 'head_back'
    m = g == 'torso'; f = halves(m, -n[:, 1]); out[m & f], out[m & ~f] = 'torso_front', 'torso_back'
    for s, sd in (('L', left), ('R', ~left)):
        sg = 1 if s == 'L' else -1; ph = np.array([.80 * sg, 0, .55]); ph = ph / np.linalg.norm(ph)
        m = (g == 'ear') & sd; f = halves(m, -n[:, 1]); out[m & f], out[m & ~f] = 'ear_in_' + s, 'ear_out_' + s
        m = hand & sd; f = halves(m, n @ ph); out[m & f], out[m & ~f] = 'hand_back_' + s, 'hand_palm_' + s
        m = foot & sd; f = halves(m, n[:, 2] + .25); out[m & f], out[m & ~f] = 'foot_top_' + s, 'foot_sole_' + s
        for k in ('arm', 'leg'): out[(g == k) & sd] = f'{k}_{s}'
    out[cavity[Q].all(1)] = 'mouth'; return out.astype(str), adj
def seams(X, Q, reg, adj, hidden):
    """edges to cut: region borders, plus one path between the open ends of every tube"""
    cut = {e for e, p in adj.items() if len(p) < 2 or reg[p[0]] != reg[p[1]]}
    for r in np.unique(reg):
        fs = np.nonzero(reg == r)[0]; es = {(min(a, b), max(a, b)) for i in fs for a, b in zip(Q[i], np.roll(Q[i], -1))}; bd = [e for e in es if e in cut]; vs = {v for e in es for v in e}; par = {v: v for e in bd for v in e}
        if r == 'tail': k = max(vs, key=lambda v: X[v, 1]); par[k] = k      # cut the tail open to its tip
        def root(v):
            while par[v] != v: v = par[v]
            return v
        for a, b in bd: par[root(a)] = root(b)
        nbv = {}; [(nbv.setdefault(a, []).append(b), nbv.setdefault(b, []).append(a)) for a, b in es]; cost = hidden(r)
        while len({root(v) for v in par}) > 1:
            L = {}; [L.setdefault(root(v), set()).add(v) for v in par]; k = min(L, key=lambda q: len(L[q])); src = L[k]; dst = set(par) - src; D = {v: 0. for v in src}; prev = {}; h = [(0., v) for v in src]; heapq.heapify(h); hit = None
            while h:
                d, v = heapq.heappop(h)
                if d > D[v]: continue
                if v in dst: hit = v; break
                for w in nbv[v]:
                    c = d + np.linalg.norm(X[v] - X[w]) * (1 + cost((X[v] + X[w]) / 2))
                    if c < D.get(w, 1e9): D[w] = c; prev[w] = v; heapq.heappush(h, (c, w))
            if hit is None: break
            v = hit
            while v in prev: u = prev[v]; cut.add((min(u, v), max(u, v))); par.setdefault(u, u); par.setdefault(v, v); par[root(u)] = root(v); v = u
    return cut
def hidden(r):       # low cost where a cut is least visible
    if r.startswith('arm'): s = 1 if r.endswith('L') else -1; return lambda p: 30 * max(0, (p[0] * s - .10) * .62 + (p[2] - .565) * .78 + .035)      # underside
    if r.startswith('leg'): return lambda p: 40 * max(0, abs(p[0]) - .035)      # inside
    if r == 'tail': return lambda p: 60 * max(0, p[2] - .30)
    return lambda p: 0.
def unwrap(objs, body, reg, cut):
    """objs: temporary copies of all textured parts; returns {object name: loop uv}"""
    bpy.ops.object.select_all(action='DESELECT'); part_reg = {}
    for o in objs:
        me = o.data; me.uv_layers.new(name='UVMap') if not me.uv_layers else None; bm = bmesh.new(); bm.from_mesh(me); bm.edges.ensure_lookup_table()
        if o is body:
            for e in bm.edges: a, b = (v.index for v in e.verts); e.seam = (min(a, b), max(a, b)) in cut
        else:       # closed lathe shapes: one cut from pole to pole on the side facing the head
            todo = set(bm.verts)
            while todo:
                st = [todo.pop()]; comp = set(st)
                while st:
                    for e in st.pop().link_edges:
                        for w in e.verts:
                            if w not in comp: comp.add(w); st.append(w)
                todo -= comp; pole = sorted((v for v in comp if len(v.link_edges) > 5), key=lambda v: v.index); a, b = (pole[0], pole[-1]) if len(pole) > 1 else (min(comp, key=lambda v: v.index), max(comp, key=lambda v: v.index)); D = {a: 0.}; prev = {}; h = [(0., a.index, a)]
                while h:
                    d, _, v = heapq.heappop(h)
                    if v is b: break
                    for e in v.link_edges:
                        w = e.other_vert(v); c = d + e.calc_length() * (1 + 30 * abs(v.co.x + w.co.x) * (o.name.startswith('Cheek')))
                        if c < D.get(w, 1e9): D[w] = c; prev[w] = (v, e); heapq.heappush(h, (c, w.index, w))
                v = b
                while v in prev: v, e = prev[v]; e.seam = True
        bm.to_mesh(me); bm.free(); o.select_set(True)
    bpy.context.view_layer.objects.active = body; bpy.ops.object.mode_set(mode='EDIT'); bpy.ops.mesh.select_all(action='SELECT'); bpy.ops.uv.unwrap(method='MINIMUM_STRETCH', fill_holes=True, iterations=60, margin=.001); bpy.ops.uv.select_all(action='SELECT'); bpy.ops.uv.average_islands_scale(); bpy.ops.object.mode_set(mode='OBJECT')
    SC = dict(head_front=1.35, ear_in_L=1.2, ear_in_R=1.2, mouth=.8, foot_sole_L=.75, foot_sole_R=.75, hand_palm_L=.9, hand_palm_R=.9); PS = dict(Nose=.7, Teeth_Upper=.55, Teeth_Lower=.55, Tongue=.6, Brows=1.2, Cheek_Tufts=1., Hair_Tuft=1.)
    for o in objs:
        uv = getuv(o); f = np.repeat([SC.get(r, 1.) for r in reg], 4) if o is body else np.full(len(uv), PS.get(o.name.replace('uv_', ''), 1.)); setuv(o, uv * f[:, None])
    bpy.ops.object.mode_set(mode='EDIT'); bpy.ops.mesh.select_all(action='SELECT'); bpy.ops.uv.select_all(action='SELECT'); bpy.ops.uv.pack_islands(rotate=True, rotate_method='ANY', scale=True, margin_method='FRACTION', margin=.0045, shape_method='CONCAVE'); bpy.ops.object.mode_set(mode='OBJECT'); return {o.name: getuv(o) for o in objs}
def getuv(o): a = np.empty(len(o.data.loops) * 2, np.float32); o.data.uv_layers[0].data.foreach_get('uv', a); return a.reshape(-1, 2)
def setuv(o, uv): o.data.uv_layers[0].data.foreach_set('uv', np.asarray(uv, np.float32).ravel()); o.data.update()
def quality(X, Q, uv, reg):
    """stretch of the layout: 1 = no distortion"""
    U = uv.reshape(-1, 4, 2).astype(float); P = X[Q]; out = {}; s1 = []; ar = []
    for a, b, c in ((0, 1, 2), (0, 2, 3)):
        e1, e2 = P[:, b] - P[:, a], P[:, c] - P[:, a]; x = np.linalg.norm(e1, axis=1); t = e1 / x[:, None]; u = (e2 * t).sum(1); w = np.linalg.norm(e2 - u[:, None] * t, axis=1); d1, d2 = U[:, b] - U[:, a], U[:, c] - U[:, a]; Ju = d1 / x[:, None]; Jv = (d2 - Ju * u[:, None]) / np.maximum(w, 1e-9)[:, None]; J = np.stack([Ju, Jv], 2); s1.append(np.linalg.svd(J, compute_uv=False)); ar.append(np.linalg.det(J) * x * w / 2)
    s = np.stack(s1); A = np.stack(ar)
    for r in np.unique(reg): m = reg == r; q = (s[:, m, 0] / np.maximum(s[:, m, 1], 1e-9)).ravel(); out[r] = dict(density=round(float(np.sqrt(np.abs(A[:, m]).sum() / (np.abs(A[:, m]) / np.maximum(s[:, m].prod(2), 1e-12)).sum())), 3), stretch_median=round(float(np.median(q)), 2), stretch_95=round(float(np.quantile(q, .95)), 2), flipped=int((A[:, m] < 0).sum()))
    return out, float(np.abs(A).sum())
