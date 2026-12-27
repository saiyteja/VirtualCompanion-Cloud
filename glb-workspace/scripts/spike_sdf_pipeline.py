"""THROWAWAY feasibility spike: SDF -> quad mesh -> automatic weights -> bake -> GLB. Not the character."""
import bpy, numpy as np, sys, time, os, math
from skimage.measure import marching_cubes
OUT=sys.argv[1]; t0=time.time()
def lap(m):
    global t0; print(f'LAP {m}: {time.time()-t0:.1f}s',flush=True); t0=time.time()
A=lambda *p: np.array(p,np.float32)
J={'root':(None,A(0,0,0),A(0,0,.1)),'hips':('root',A(0,.01,.30),A(0,0,.40)),'spine':('hips',A(0,0,.40),A(0,0,.48)),'chest':('spine',A(0,0,.48),A(0,0,.575)),
'neck':('chest',A(0,0,.575),A(0,-.01,.62)),'head':('neck',A(0,-.01,.62),A(0,-.01,.93)),'jaw':('head',A(0,-.06,.685),A(0,-.2,.655))}
tl=[A(0,.07,.30),A(0,.15,.27),A(0,.23,.27),A(0,.31,.31),A(0,.37,.38),A(0,.40,.46)]
for i in range(5): J[f'tail_0{i+1}']=('hips' if i==0 else f'tail_0{i}',tl[i],tl[i+1])
L={'shoulder':('chest',A(.03,0,.555),A(.115,0,.555)),'upper_arm':('shoulder',A(.115,0,.555),A(.235,0,.435)),'forearm':('upper_arm',A(.235,0,.435),A(.34,-.01,.33)),
'paw_hand':('forearm',A(.34,-.01,.33),A(.40,-.015,.265)),'thigh':('hips',A(.075,0,.30),A(.09,-.015,.165)),'shin':('thigh',A(.09,-.015,.165),A(.09,.01,.045)),
'paw_foot':('shin',A(.09,.01,.045),A(.09,-.06,.02)),'toe':('paw_foot',A(.09,-.06,.02),A(.09,-.1,.02))}
M=A(-1,1,1)
for s,m in (('L',A(1,1,1)),('R',M)):
    for k,(p,a,b) in L.items(): J[f'{k}.{s}']=(p+'.'+s if p in L else p,a*m,b*m)
def cap(P,a,b,ra,rb):
    ab=b-a; h=np.clip(((P-a)@ab)/(ab@ab),0,1); return np.linalg.norm(P-a-h[:,None]*ab,axis=1)-(ra+(rb-ra)*h)
def ell(P,c,r):
    q=(P-c); k0=np.linalg.norm(q/r,axis=1); k1=np.linalg.norm(q/(r*r),axis=1); return k0*(k0-1)/np.maximum(k1,1e-6)
def smin(a,b,k): h=np.clip(.5+.5*(b-a)/k,0,1); return b+(a-b)*h-k*h*(1-h)
prim=[]  # bone, fn, blend
C=lambda bone,a,b,ra,rb,k: prim.append((bone,lambda P:cap(P,a,b,ra,rb),k))
D=lambda bone,c,r,k: prim.append((bone,lambda P:ell(P,A(*c),A(*r)),k))
D('hips',(0,.01,.335),(.105,.09,.085),.03); D('spine',(0,0,.43),(.093,.08,.08),.04); D('chest',(0,0,.52),(.105,.08,.075),.04)
C('neck',A(0,0,.57),A(0,-.01,.64),.06,.07,.03); D('head',(0,-.01,.775),(.185,.16,.16),.03); D('head',(0,-.155,.71),(.08,.06,.05),.035)
rt=[.036,.036,.04,.045,.043,.018]
for i in range(5): C(f'tail_0{i+1}',tl[i],tl[i+1],rt[i],rt[i+1],.02)
for s,m in (('L',A(1,1,1)),('R',M)):
    g=lambda *p:A(*p)*m
    C('head',g(.10,0,.87),g(.155,.01,.985),.05,.012,.02)
    C(f'upper_arm.{s}',g(.10,0,.55),g(.235,0,.435),.045,.034,.025); C(f'forearm.{s}',g(.235,0,.435),g(.34,-.01,.33),.036,.027,.015)
    D(f'paw_hand.{s}',tuple(g(.36,-.012,.308)),(.032,.026,.034),.012)
    for dx,dy,dz in ((.05,-.035,-.045),(.056,-.008,-.052),(.045,.02,-.05),(.005,-.052,-.02)): C(f'paw_hand.{s}',g(.36,-.012,.308),g(.36+dx,-.012+dy,.308+dz),.016,.0125,.006)
    C(f'thigh.{s}',g(.07,0,.30),g(.09,-.015,.165),.062,.043,.03); C(f'shin.{s}',g(.09,-.015,.165),g(.09,.01,.05),.043,.032,.015)
    D(f'paw_foot.{s}',tuple(g(.092,-.03,.032)),(.042,.068,.034),.015)
    for x in (-.024,0,.024): C(f'toe.{s}',g(.092+x,-.06,.024),g(.092+x*1.15,-.095,.02),.018,.016,.006)
def carve(P,d):
    for sx in (1,-1): d=np.maximum(d,-(np.linalg.norm(P-A(.075*sx,-.135,.79),axis=1)-.052))
    return np.maximum(d,-ell(P,A(0,-.185,.683),A(.052,.075,.010)))
def field(P):
    d=np.full(len(P),9.,np.float32)
    for _,f,k in prim: d=smin(d,f(P),k)
    return carve(P,d)
h=.005; ax=[np.arange(lo,hi,h,np.float32) for lo,hi in ((-.46,.46),(-.26,.48),(-.03,1.03))]
G=np.stack(np.meshgrid(*ax,indexing='ij'),-1).reshape(-1,3); vol=np.concatenate([field(c) for c in np.array_split(G,24)]).reshape([len(a) for a in ax]); lap(f'SDF {vol.size/1e6:.1f}M samples')
v,f,_,_=marching_cubes(vol,0,spacing=(h,)*3); v+=[a[0] for a in ax]; print('MC',len(v),len(f))
bpy.ops.wm.read_factory_settings(use_empty=True); sc=bpy.context.scene
def mk(n,v,f):
    me=bpy.data.meshes.new(n); me.from_pydata(v.tolist(),[],f.tolist()); me.update(); o=bpy.data.objects.new(n,me); sc.collection.objects.link(o)
    bpy.ops.object.select_all(action='DESELECT'); o.select_set(True); bpy.context.view_layer.objects.active=o; return o
hi=mk('hi',v,f[:,::-1]); lap('marching cubes')
lo=mk('Character',v*100,f[:,::-1]); lo.data.remesh_voxel_size=.45; print('VOX',bpy.ops.object.voxel_remesh()); lo.data.use_mirror_x=True; print('QF',bpy.ops.object.quadriflow_remesh(mode='FACES',target_faces=9000,use_mesh_symmetry=True)); lap('quadriflow')
me=lo.data; n=len(me.vertices); X=np.empty(n*3,np.float32); me.vertices.foreach_get('co',X); X=X.reshape(-1,3)/100
for _ in range(3): # project onto the exact surface
    e=.002; d=field(X); g=np.stack([field(X+np.eye(3,dtype=np.float32)[i]*e)-field(X-np.eye(3,dtype=np.float32)[i]*e) for i in range(3)],1)/(2*e); X-=np.clip(d,-.004,.004)[:,None]*g/np.maximum(np.linalg.norm(g,axis=1),.3)[:,None]
me.vertices.foreach_set('co',X.ravel()); me.update(); me.polygons.foreach_set('use_smooth',[True]*len(me.polygons))
val=np.zeros(n,int)
for e_ in me.edges: val[list(e_.vertices)]+=1
print('LO verts',n,'faces',len(me.polygons),'quads%',100*np.mean([len(p.vertices)==4 for p in me.polygons]),'valence4%',100*np.mean(val==4),'surface err max',np.abs(field(X)).max())
Q=X*A(-1,1,1); from scipy.spatial import cKDTree; print('LO symmetry error max/median',cKDTree(X).query(Q)[0].max(),np.median(cKDTree(X).query(Q)[0]),'components',len(set(__import__('scipy.sparse.csgraph',fromlist=['x']).connected_components(__import__('scipy.sparse',fromlist=['x']).coo_matrix((np.ones(len(me.edges)),np.array([e.vertices for e in me.edges]).T),shape=(n,n)))[1])))
# weights straight from the primitives
bones=list(J); W=np.zeros((n,len(bones)))
dist=np.full((n,len(bones)),9.)
for b,fn,_ in prim: i=bones.index(b); dist[:,i]=np.minimum(dist[:,i],fn(X))
W=np.exp(-(dist-dist.min(1,keepdims=True))/.012); hd=bones.index('head'); jw=np.clip((.683-X[:,2])/.012+.0,0,1)*np.clip((-.09-X[:,1])/.05,0,1)*(X[:,2]>.6); W[:,bones.index('jaw')]=W[:,hd]*jw; W[:,hd]*=1-jw
nb=[[] for _ in range(n)]
for e_ in me.edges: a,b=e_.vertices; nb[a].append(b); nb[b].append(a)
E=np.array([e_.vertices for e_ in me.edges]); deg=np.bincount(E.ravel(),minlength=n)[:,None]
for _ in range(4):
    S=np.zeros_like(W); np.add.at(S,E[:,0],W[E[:,1]]); np.add.at(S,E[:,1],W[E[:,0]]); W=.5*W+.5*S/deg
o4=np.argsort(-W,1)[:,4:]; np.put_along_axis(W,o4,0,1); W/=W.sum(1,keepdims=True)
for i,b in enumerate(bones):
    vg=lo.vertex_groups.new(name=b)
    for j in np.nonzero(W[:,i]>.004)[0]: vg.add([int(j)],float(W[j,i]),'REPLACE')
lap('weights')
bpy.data.libraries.write(os.path.dirname(OUT)+'/lo.blend',{lo})
# UV + bake of a procedural colour and fur bump
bpy.ops.object.select_all(action='DESELECT'); lo.select_set(True); bpy.context.view_layer.objects.active=lo
bpy.ops.object.mode_set(mode='EDIT'); bpy.ops.mesh.select_all(action='SELECT'); bpy.ops.uv.smart_project(angle_limit=1.15,island_margin=.004); bpy.ops.object.mode_set(mode='OBJECT'); lap('uv')
def mat(name,col,rough): 
    m=bpy.data.materials.new(name); m.use_nodes=True; b=m.node_tree.nodes['Principled BSDF']; b.inputs['Base Color'].default_value=(*col,1); b.inputs['Roughness'].default_value=rough; return m
Xh=np.asarray(v,np.float32); cream=np.maximum(1-((Xh[:,0]/.075)**2+((Xh[:,2]-.42)/.125)**2),0)*(Xh[:,1]<-.02)+np.maximum(1.2-((Xh[:,0]/.095)**2+((Xh[:,2]-.695)/.05)**2),0)*(Xh[:,1]<-.1)
cr=np.clip(cream*6,0,1)[:,None]; col=np.hstack([A(.86,.25,.035)*(1-cr)+A(.95,.80,.55)*cr,np.ones((len(Xh),1))]).astype(np.float32)
ca=hi.data.color_attributes.new('Col','FLOAT_COLOR','POINT'); ca.data.foreach_set('color',col.ravel())
hm=mat('hi',(1,1,1),.7); nt=hm.node_tree; N=nt.nodes; bs=N['Principled BSDF']; at=N.new('ShaderNodeAttribute'); at.attribute_name='Col'; nt.links.new(at.outputs['Color'],bs.inputs['Base Color'])
tc=N.new('ShaderNodeTexCoord'); mp=N.new('ShaderNodeMapping'); mp.inputs['Scale'].default_value=(90,90,16); nz=N.new('ShaderNodeTexNoise'); nz.inputs['Scale'].default_value=1.6; nz.inputs['Detail'].default_value=3; bp=N.new('ShaderNodeBump'); bp.inputs['Distance'].default_value=.004; bp.inputs['Strength'].default_value=.6
nt.links.new(tc.outputs['Object'],mp.inputs[0]); nt.links.new(mp.outputs[0],nz.inputs[0]); nt.links.new(nz.outputs[0],bp.inputs['Height']); nt.links.new(bp.outputs[0],bs.inputs['Normal']); hi.data.materials.append(hm)
fm=mat('Fur',(1,1,1),.75); lo.data.materials.clear(); lo.data.materials.append(fm); nt=fm.node_tree; imgs={}
for k in ('col','nrm'):
    im=bpy.data.images.new(k,1024,1024); im.colorspace_settings.name='sRGB' if k=='col' else 'Non-Color'; t=nt.nodes.new('ShaderNodeTexImage'); t.image=im; imgs[k]=t
sc.render.engine='CYCLES'; sc.cycles.samples=1; sc.cycles.device='CPU'
hi.select_set(True); lo.select_set(True); bpy.context.view_layer.objects.active=lo; R=dict(use_selected_to_active=True,cage_extrusion=.012,max_ray_distance=.03,margin=8)
nt.nodes.active=imgs['col']; bpy.ops.object.bake(type='DIFFUSE',pass_filter={'COLOR'},**R); nt.nodes.active=imgs['nrm']; bpy.ops.object.bake(type='NORMAL',**R); lap('bake 2x1024')
b=nt.nodes['Principled BSDF']; nt.links.new(imgs['col'].outputs[0],b.inputs['Base Color']); nm=nt.nodes.new('ShaderNodeNormalMap'); nt.links.new(imgs['nrm'].outputs[0],nm.inputs['Color']); nt.links.new(nm.outputs[0],b.inputs['Normal'])
for i in imgs.values(): i.image.pack()
bpy.data.objects.remove(hi)
# eyes
objs=[lo]
for s,sx in (('L',1),('R',-1)):
    for nme,c,r,cl in (('Eye',(.075*sx,-.135,.79),.05,(.95,.95,.95)),('Iris',(.072*sx,-.1545,.79),.034,(.22,.08,.02)),('Pupil',(.071*sx,-.1625,.79),.0275,(.004,.004,.004))):
        bpy.ops.mesh.primitive_uv_sphere_add(segments=24,ring_count=12,radius=r,location=c); o=bpy.context.object; o.name=f'{nme}.{s}'; bpy.ops.object.transform_apply(); bpy.ops.object.shade_smooth()
        o.data.materials.append(mat(nme+s,cl,.08)); o.vertex_groups.new(name='head').add(list(range(len(o.data.vertices))),1,'REPLACE'); objs.append(o)
# armature
ad=bpy.data.armatures.new('CreatureRig'); ar=bpy.data.objects.new('CreatureRig',ad); sc.collection.objects.link(ar); bpy.context.view_layer.objects.active=ar; bpy.ops.object.mode_set(mode='EDIT')
for k,(p,a,b) in J.items():
    e=ad.edit_bones.new(k); e.head=a.tolist(); e.tail=b.tolist()
    if p: e.parent=ad.edit_bones[p]
bpy.ops.object.mode_set(mode='OBJECT')
for o in objs: o.parent=ar; o.modifiers.new('Armature','ARMATURE').object=ar
bpy.ops.export_scene.gltf(filepath=OUT,export_format='GLB',export_tangents=True); lap('export'); print('SIZE',os.path.getsize(OUT))
