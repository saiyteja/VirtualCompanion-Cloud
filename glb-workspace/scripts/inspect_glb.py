import json,struct,sys
import numpy as np
CT={5120:'i1',5121:'u1',5122:'<i2',5123:'<u2',5125:'<u4',5126:'<f4'};N={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}
for f in sys.argv[1:]:
    b=open(f,'rb').read();l=struct.unpack('<I',b[12:16])[0];g=json.loads(b[20:20+l]);B=b[28+l:]
    print('=====',f,len(b),g['asset'],'ext',g.get('extensionsUsed'),g.get('extensionsRequired'))
    A=g['accessors'];V=g['bufferViews']
    print({k:len(v) for k,v in g.items() if isinstance(v,list)}, 'scene roots',[g['nodes'][n].get('name') for n in g['scenes'][0]['nodes']])
    def rd(i):
        a=A[i];v=V[a['bufferView']];n=N[a['type']];o=v.get('byteOffset',0)+a.get('byteOffset',0)
        return np.frombuffer(B,CT[a['componentType']],a['count']*n,o).reshape(-1,n)
    par={c:i for i,n in enumerate(g['nodes']) for c in n.get('children',[])}
    for m in g.get('meshes',[]):
        for p in m['primitives']:
            pa=A[p['attributes']['POSITION']]
            print(' mesh',m.get('name'),'mat',p.get('material'),'v',pa['count'],'tris',A[p['indices']]['count']//3 if 'indices' in p else None,'attrs',list(p['attributes']),'morph',len(p.get('targets',[])),pa.get('min'),pa.get('max'))
        if m.get('extras'):print('  extras',str(m['extras'])[:400])
    for m in g.get('materials',[]):print(' mat',json.dumps(m)[:300])
    for im in g.get('images',[]):
        v=V[im['bufferView']];o=v.get('byteOffset',0);d=B[o:o+v['byteLength']]
        import io
        from PIL import Image;I=Image.open(io.BytesIO(d));print(' img',im.get('name'),im.get('mimeType'),I.size,len(d))
    for s in g.get('skins',[]):print(' skin',s.get('name'),'joints',len(s['joints']))
    def dep(i,d=0):
        n=g['nodes'][i];print('  '+' '*d+str(i),n.get('name'),{k:([round(x,3) for x in v] if isinstance(v,list) else v) for k,v in n.items() if k in('translation','rotation','scale','mesh','skin','extras')})
        for c in n.get('children',[]):dep(c,d+1)
    if len(g['nodes'])<150:
        for r in g['scenes'][0]['nodes']:dep(r)
    by=0
    for i,a in enumerate(g.get('animations',[])):
        ch=a['channels'];t=max(float(rd(s['input']).max()) for s in a['samplers']);k=max(A[s['input']]['count'] for s in a['samplers'])
        mv=set()
        for c in ch:
            v=rd(a['samplers'][c['sampler']]['output']).astype(float)
            if np.ptp(v,axis=0).max()>1e-3: mv.add(g['nodes'][c['target']['node']].get('name')+'.'+c['target']['path'][0])
        print(' anim',i,a.get('name'),'dur %.3f'%t,'keys',k,'ch',len(ch),'moving',len(mv),sorted(mv)[:60],{s.get('interpolation') for s in a['samplers']})
