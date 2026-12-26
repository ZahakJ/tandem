# Coral Quest, drawn from nothing by this script. venv/bin/python coral.py top|reef <width> <height> <samples> <out.png>
import bpy, sys, math, random
import numpy as np
from mathutils import Vector, noise as mn
which, W, H, S, OUT = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene; rng = random.Random(5); np.random.seed(5)
def lin(h):
    v=[int(h[i:i+2],16)/255 for i in (0,2,4)]; return tuple(x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4 for x in v)+(1,)
DEEP,TEAL,AQUA,GLOW,CORAL,PEACH=map(lin,("04101f","0f4c75","3fb8c4","7fe7dc","ff6f61","ffc09a"))

class M:  # a material, short to write
    def __init__(s,name):
        s.m=bpy.data.materials.new(name); s.m.use_nodes=True; s.t=s.m.node_tree; s.t.nodes.clear(); s.o=s.n("ShaderNodeOutputMaterial")
    def n(s,k,**a):
        x=s.t.nodes.new(k)
        for q,v in a.items(): setattr(x,q,v)
        return x
    def l(s,a,b): s.t.links.new(a,b)
    def put(s,node,**v):
        for k,x in v.items():
            i=node.inputs[k.replace("_"," ")]
            if hasattr(x,"links") or hasattr(x,"is_output"): s.l(x,i)
            else: i.default_value=x
        return node
    def math(s,op,a,b=0.0,clamp=False):
        x=s.n("ShaderNodeMath",operation=op,use_clamp=clamp)
        for i,v in enumerate((a,b)):
            if isinstance(v,(int,float)): x.inputs[i].default_value=v
            else: s.l(v,x.inputs[i])
        return x.outputs[0]
    def ramp(s,f,stops):
        r=s.n("ShaderNodeValToRGB"); e=r.color_ramp.elements
        while len(e)<len(stops): e.new(.5)
        for q,(p,c) in zip(e,stops): q.position=p; q.color=c
        s.l(f,r.inputs[0]); return r.outputs[0]
    def noise(s,scale,detail=8,rough=.55,vec=None,dist=0):
        x=s.n("ShaderNodeTexNoise"); s.put(x,Scale=scale,Detail=detail,Roughness=rough,Distortion=dist)
        if vec is not None: s.l(vec,x.inputs["Vector"])
        return x.outputs[0]
    def coord(s,k="Object"): return s.n("ShaderNodeTexCoord").outputs[k]
    def mixc(s,f,a,b,mode="MIX"):
        x=s.n("ShaderNodeMix",data_type="RGBA",blend_type=mode); ins=[i for i in x.inputs if i.enabled]
        for i,v in zip(ins,(f,a,b)):
            if isinstance(v,(int,float,tuple)): i.default_value=v
            else: s.l(v,i)
        return [o for o in x.outputs if o.enabled][0]
    def emit(s,c,k=1.0):
        x=s.n("ShaderNodeEmission")
        for i,v in enumerate((c,k)):
            if isinstance(v,(int,float,tuple)): x.inputs[i].default_value=v
            else: s.l(v,x.inputs[i])
        return x.outputs[0]
    def mix(s,f,a,b):
        x=s.n("ShaderNodeMixShader")
        if isinstance(f,(int,float)): x.inputs[0].default_value=f
        else: s.l(f,x.inputs[0])
        s.l(a,x.inputs[1]); s.l(b,x.inputs[2]); return x.outputs[0]
    def haze(s,shader,near,far,colour,most=1.0,power=1.0,low=None):  # the air between: more of it further away, and near the water
        d=s.n("ShaderNodeCameraData").outputs["View Distance"]
        f=s.math("DIVIDE",s.math("SUBTRACT",d,near),far-near,True); f=s.math("MULTIPLY",s.math("POWER",f,power),most)
        if low:
            z=s.n("ShaderNodeSeparateXYZ"); s.l(s.n("ShaderNodeNewGeometry").outputs["Position"],z.inputs[0]); wisp=s.math("ADD",.6,s.math("MULTIPLY",s.noise(.012,6,.6,s.n("ShaderNodeNewGeometry").outputs["Position"]),.8))
            m=s.math("POWER",2.718,s.math("DIVIDE",s.math("MULTIPLY",z.outputs[2],-1.0),s.math("MULTIPLY",wisp,low))); f=s.math("ADD",s.math("MULTIPLY",f,.62),s.math("MULTIPLY",m,s.math("MULTIPLY",f,.75)),True)
            colour=s.mixc(s.math("MINIMUM",m,1.0),lin("2a7f9a"),colour)
        return s.mix(f,shader,s.emit(colour))
    def out(s,shader): s.l(shader,s.o.inputs[0]); return s.m

def mesh(name,v,f,mat,smooth=True):
    me=bpy.data.meshes.new(name); me.from_pydata([tuple(p) for p in v],[],[tuple(int(i) for i in q) for q in f]); me.update()
    if smooth: me.polygons.foreach_set("use_smooth",[True]*len(me.polygons))
    o=bpy.data.objects.new(name,me); sc.collection.objects.link(o)
    if mat: me.materials.append(mat)
    return o
def grid(nx,ny):
    i=np.arange((nx-1)*(ny-1)); r=i//(nx-1); a=i+r; return np.stack([a,a+1,a+1+nx,a+nx],1)
# value noise, many octaves, on arrays
def vnoise(x,y,seed):
    r=np.random.RandomState(seed).rand(256,256); xi=np.floor(x).astype(int); yi=np.floor(y).astype(int); u=x-xi; v=y-yi
    u=u*u*u*(u*(u*6-15)+10); v=v*v*v*(v*(v*6-15)+10); g=lambda a,b:r[a%256,b%256]
    return (g(xi,yi)*(1-u)+g(xi+1,yi)*u)*(1-v)+(g(xi,yi+1)*(1-u)+g(xi+1,yi+1)*u)*v
def ridged(x,y,seed,o=9):
    t=0;a=.5;w=1
    for k in range(o):
        n=1-np.abs(2*vnoise(x,y,seed+k)-1); n=n*n*w; w=np.clip(n*1.9,0,1); t=t+a*n; a*=.5; x,y=(x*1.62+y*1.18+7.1),(y*1.62-x*1.18+3.7)
    return t
def fbm(x,y,seed,o=6):
    t=0;a=.5
    for k in range(o): t=t+a*vnoise(x,y,seed+k); a*=.5; x=x*2.03+3.1; y=y*2.03+1.7
    return t
def sun(d,k,c,a):
    l=bpy.data.lights.new("sun","SUN"); l.energy=k; l.color=c[:3]; l.angle=math.radians(a); o=bpy.data.objects.new("sun",l); o.rotation_euler=Vector(d).to_track_quat("-Z","Y").to_euler(); sc.collection.objects.link(o)
def camera(loc,pitch,lens,yaw=0):
    c=bpy.data.cameras.new("c"); c.lens=lens; c.clip_end=20000; c.clip_start=.01; o=bpy.data.objects.new("c",c); o.location=loc; o.rotation_euler=(math.radians(90+pitch),0,math.radians(yaw)); sc.collection.objects.link(o); sc.camera=o
def world(build):
    w=bpy.data.worlds.new("w"); w.use_nodes=True; sc.world=w; m=M.__new__(M); m.t=w.node_tree; m.t.nodes.clear(); m.o=m.n("ShaderNodeOutputWorld"); build(m)
# A coral: branches that fork, as tapering tubes.
def branch(v,f,p,d,r,depth,spread,length,sides=7):
    q=Vector(p); d=Vector(d).normalized(); steps=5; ring=None
    for s in range(steps+1):
        a=d.orthogonal().normalized(); b=d.cross(a); rr=r*(1-.32*s/steps)*(1+.10*math.sin(s*2.3)); base=len(v)
        for k in range(sides):
            t=2*math.pi*k/sides; v.append(q+a*math.cos(t)*rr+b*math.sin(t)*rr)
        if ring is not None:
            for k in range(sides): f.append((ring+k,ring+(k+1)%sides,base+(k+1)%sides,base+k))
        ring=base
        if s<steps: d=(d+Vector((rng.uniform(-1,1),rng.uniform(-1,1),rng.uniform(-.2,.9)))*.16).normalized(); q=q+d*length/steps
    if depth==0:
        top=len(v); v.append(q+d*r*.7)
        for k in range(sides): f.append((ring+k,ring+(k+1)%sides,top))
        return
    for _ in range(rng.choice((2,2,3))):
        n=(d+Vector((rng.uniform(-1,1),rng.uniform(-1,1),rng.uniform(-.1,.8)))*spread).normalized(); branch(v,f,q-d*r*.3,n,r*.70,depth-1,spread,length*rng.uniform(.68,.9),sides)


SUNDIR=Vector((-.80,.60,.055)).normalized()   # where the sun has just gone down: behind the left peaks
def sky(m):
    d=m.coord("Generated"); sep=m.n("ShaderNodeSeparateXYZ"); m.l(d,sep.inputs[0]); z=m.math("ABSOLUTE",sep.outputs[2])
    warm=m.ramp(z,[(0,lin("ff9a6b")),(.035,lin("f98a72")),(.08,lin("c97f8c")),(.15,lin("5f7f9e")),(.27,lin("1f4c73")),(.5,lin("0a2342")),(1,lin("040c1c"))])
    cool=m.ramp(z,[(0,lin("d79a92")),(.03,lin("a98b9c")),(.08,lin("5d7f9d")),(.16,lin("2b5a80")),(.30,lin("123557")),(.5,lin("081c36")),(1,lin("030918"))])
    dv=m.n("ShaderNodeVectorMath",operation="DOT_PRODUCT"); m.l(d,dv.inputs[0]); dv.inputs[1].default_value=SUNDIR; t=m.math("POWER",m.math("ADD",m.math("MULTIPLY",dv.outputs["Value"],.5),.5,True),3.2); c=m.mixc(t,cool,warm)
    # Thin high cloud, drawn out flat by the distance, lit from below by the sun that is gone.
    q=m.math("ADD",z,.10); cv=m.n("ShaderNodeCombineXYZ"); m.l(m.math("DIVIDE",sep.outputs[0],q),cv.inputs[0]); m.l(m.math("DIVIDE",sep.outputs[1],q),cv.inputs[1]); mp=m.n("ShaderNodeMapping"); m.l(cv.outputs[0],mp.inputs[0]); mp.inputs["Scale"].default_value=(.42,1.5,1); mp.inputs["Rotation"].default_value=(0,0,.35)
    n=m.noise(.95,14,.60,mp.outputs[0],.55); cover=m.noise(.33,4,.5,mp.outputs[0]); cl=m.math("MULTIPLY",m.math("SUBTRACT",n,.47,True),m.math("MULTIPLY",m.math("SUBTRACT",cover,.36,True),17),True); cl=m.math("MULTIPLY",cl,m.ramp(z,[(0,(0,0,0,1)),(.02,(.7,)*3+(1,)),(.22,(.9,)*3+(1,)),(.5,(.25,)*3+(1,))]))
    lit=m.mixc(t,m.ramp(z,[(0,lin("e0a09a")),(.12,lin("9a7f96")),(.35,lin("34506f"))]),m.ramp(z,[(0,lin("ffb285")),(.10,lin("ff8f78")),(.22,lin("c86f7e")),(.42,lin("4a5876"))])); c=m.mixc(m.math("MULTIPLY",cl,.85),c,lit)
    stars=None
    for sc_,cut,k in ((160,.045,3.2),(330,.06,1.2),(60,.018,9.0)):
        v=m.n("ShaderNodeTexVoronoi"); m.put(v,Scale=float(sc_)); m.l(d,v.inputs["Vector"]); a=m.math("POWER",m.math("SUBTRACT",1,m.math("DIVIDE",v.outputs["Distance"],cut),True),1.5)
        h=m.n("ShaderNodeSeparateColor"); m.l(v.outputs["Color"],h.inputs[0]); a=m.math("MULTIPLY",m.math("MULTIPLY",a,m.math("POWER",h.outputs[0],5.0)),k); stars=a if stars is None else m.math("ADD",stars,a)
    stars=m.math("MULTIPLY",m.math("MULTIPLY",stars,m.math("SUBTRACT",1,cl,True)),m.math("MULTIPLY",m.math("SUBTRACT",z,.13,True),4,True)); c=m.mixc(1.0,c,m.mixc(stars,(0,0,0,1),(1,.97,.93,1)),"ADD")
    b=m.n("ShaderNodeBackground"); m.l(c,b.inputs[0]); b.inputs[1].default_value=.9; m.l(b.outputs[0],m.o.inputs[0])

AIR=lin("8a8fa8")
def peakmat(near,far,most,low,snow):
    m=M("peak"); g=m.n("ShaderNodeNewGeometry"); p=g.outputs["Position"]; sep=m.n("ShaderNodeSeparateXYZ"); m.l(g.outputs["Normal"],sep.inputs[0]); ps=m.n("ShaderNodeSeparateXYZ"); m.l(p,ps.inputs[0])
    st=m.n("ShaderNodeMapping"); m.l(p,st.inputs[0]); st.inputs["Scale"].default_value=(1,1,3.4); st.inputs["Rotation"].default_value=(.25,.12,0)
    n=m.noise(.045,14,.68,st.outputs[0],.3); fine=m.noise(.45,12,.7,p); rock=m.ramp(m.math("ADD",m.math("MULTIPLY",n,.65),m.math("MULTIPLY",fine,.35)),[(.32,lin("14161b")),(.47,lin("2f3034")),(.58,lin("4d4845")),(.72,lin("6e665f"))])
    b=m.n("ShaderNodeBump"); m.put(b,Strength=.9,Distance=3.0); m.l(m.math("ADD",m.noise(.11,14,.72,p),m.math("MULTIPLY",fine,.25)),b.inputs["Height"])
    sf=m.math("MULTIPLY",m.math("ADD",m.math("SUBTRACT",sep.outputs[2],.50),m.math("ADD",m.math("DIVIDE",m.math("SUBTRACT",ps.outputs[2],snow),snow*2.6),m.math("MULTIPLY",m.math("SUBTRACT",n,.5),1.5))),5,True)
    d=m.n("ShaderNodeBsdfPrincipled"); m.l(m.mixc(sf,rock,lin("e6ebf2")),d.inputs["Base Color"]); m.l(m.math("SUBTRACT",.92,m.math("MULTIPLY",sf,.35)),d.inputs["Roughness"]); m.l(b.outputs[0],d.inputs["Normal"]); d.inputs["Specular IOR Level"].default_value=.25
    return m.out(m.haze(d.outputs[0],near,far,AIR,most,.85,low))
def erode(Z,cell,it=60):   # loose rock slides down: straight slopes and sharp crests, as on real mountains
    for q in range(it):
        for ax,sh in ((0,1),(0,-1),(1,1),(1,-1)):
            dz=Z-np.roll(Z,sh,ax); mv=np.clip(dz-cell*1.15,0,None)*.12; Z=Z-mv+np.roll(mv,-sh,ax)
    return Z
def massif(cx,cy,wx,wy,h,seed,mat,peaks,nx=1500,ny=640,f=2.6):
    x=np.linspace(-1,1,nx); y=np.linspace(-1,1,ny); X,Y=np.meshgrid(x,y); wa=(fbm(X*3+seed,Y*3,seed+90)-.5)*.28; Xw,Yw=X+wa,Y+(fbm(X*3,Y*3+seed,seed+95)-.5)*.5
    r=ridged(Xw*f*wx/wy*.5+seed,Yw*f*.5+seed*.37,seed,11); env=np.zeros_like(X)
    for px,ph,pw in peaks: q=np.sqrt(((Xw-px)/pw)**2+(Yw/.75)**2); env=np.maximum(env,ph*np.clip(1-q*.62,0,1)**1.45)
    fall=np.clip(1-np.abs(X)**6-np.abs(Y)**4,0,1); Z=h*env*(.50+.85*r)*fall; Z=erode(Z,2*wx/nx,40)-h*.02
    mesh("massif",np.stack([cx+X.ravel()*wx,cy+Y.ravel()*wy,Z.ravel()],1),grid(nx,ny),mat)
def stones(bed):  # water-worn stones on the lagoon's floor and shore
    kinds=[]
    for q in range(14):
        bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=5,radius=1); o=bpy.context.object; sx,sy,sz=1,rng.uniform(.62,.95),rng.uniform(.38,.66); off=Vector((q*7.3,q*3.1,0))
        for v in o.data.vertices: n=v.co.normalized(); k=1+.30*(mn.noise(n*.9+off))+.07*mn.noise(n*3.1+off)+.012*mn.noise(n*14+off); v.co=Vector((n.x*sx,n.y*sy,n.z*sz))*k
        o.data.polygons.foreach_set("use_smooth",[True]*len(o.data.polygons)); kinds.append(o.data); bpy.data.objects.remove(o)
    ms=[]
    for a,b in (("1c2126","4a5055"),("2e2a28","6d625a"),("3b3f3d","858a82"),("4a3530","9a7466"),("20282d","3a4a50"),("6b6660","b9b2a6")):
        m=M("stone"); p=m.coord(); d=m.n("ShaderNodeBsdfPrincipled"); inf=m.n("ShaderNodeObjectInfo"); pv=m.n("ShaderNodeVectorMath",operation="ADD"); m.l(p,pv.inputs[0]); m.l(inf.outputs["Location"],pv.inputs[1]); c=m.ramp(m.math("ADD",m.math("MULTIPLY",m.noise(1.3,12,.66,pv.outputs[0],.8),.7),m.math("MULTIPLY",m.noise(26,6,.7,pv.outputs[0]),.3)),[(.33,lin(a)),(.66,lin(b))])
        hv=m.n("ShaderNodeHueSaturation"); m.l(c,hv.inputs["Color"]); m.l(m.math("ADD",.65,m.math("MULTIPLY",inf.outputs["Random"],.7)),hv.inputs["Value"]); m.l(hv.outputs[0],d.inputs["Base Color"]); m.put(d,Roughness=.34); u=m.n("ShaderNodeBump"); m.put(u,Strength=.35,Distance=.02); m.l(m.noise(38,8,.7,pv.outputs[0]),u.inputs["Height"]); m.l(u.outputs[0],d.inputs["Normal"]); ms.append(m.out(d.outputs[0]))
    objs=[]
    for me in kinds:
        for mt in rng.sample(ms,3):
            c=me.copy(); c.materials.clear(); c.materials.append(mt); objs.append(c)
    for n,lo,hi,y0,y1 in ((5200,.025,.075,.7,7),(1700,.07,.17,.8,10),(230,.17,.34,1.6,13),(16,.38,.80,3.4,15)):
        for q in range(n):
            y=y0+(y1-y0)*rng.random()**1.25; x=rng.uniform(-1,1)*(1.0+.72*y); s=lo+(hi-lo)*rng.random()**1.8
            if lo>.3 and abs(x)<.26*y+.7: continue
            o=bpy.data.objects.new("s",rng.choice(objs)); o.location=(x,y,bed(x,y)+s*.18); o.scale=(s,)*3; o.rotation_euler=(rng.gauss(0,.22),rng.gauss(0,.22),rng.uniform(0,6.28)); sc.collection.objects.link(o)
def bedz(x,y): return -.50-.10*y-.006*y*y+.09*math.sin(x*.9+1.3)*math.cos(y*.7)+.05*mn.noise(Vector((x*.8,y*.8,3)))+max(0,abs(x)-.55*y-1.2)*.10
def place():
    world(sky)
    sun((.80,-.42,-.20),3.0,lin("ff9d78"),1.2)      # the last light, coral on the peaks that still reach it
    # The planet, pale in the evening air.
    el,az=math.radians(14.2),math.radians(12.6); D=9000; R=760; P=Vector((D*math.sin(az)*math.cos(el),D*math.cos(az)*math.cos(el),D*math.sin(el)))
    m=M("planet"); p=m.coord(); wv=m.n("ShaderNodeMapping"); m.l(p,wv.inputs[0]); wv.inputs["Scale"].default_value=(.9/R,.9/R,1.1/R); w1=m.noise(1.6,8,.6,wv.outputs[0]); sp=m.n("ShaderNodeSeparateXYZ"); m.l(p,sp.inputs[0]); lat=m.math("ADD",m.math("DIVIDE",sp.outputs[2],R),m.math("MULTIPLY",m.math("SUBTRACT",w1,.5),.085)); lv=m.n("ShaderNodeCombineXYZ"); m.l(lat,lv.inputs[2]); band=m.noise(4.6,7,.62,lv.outputs[0]); fine=m.math("ADD",m.math("MULTIPLY",band,.88),m.math("MULTIPLY",w1,.12))
    c=m.ramp(fine,[(.30,lin("8d6a62")),(.42,lin("c99a84")),(.50,lin("ecd3bb")),(.58,lin("d8ad95")),(.68,lin("a88a88")),(.78,lin("e9dccb"))]); gn=m.n("ShaderNodeNewGeometry"); dt=m.n("ShaderNodeVectorMath",operation="DOT_PRODUCT"); m.l(gn.outputs["Normal"],dt.inputs[0]); dt.inputs[1].default_value=Vector((-.80,-.34,.30)).normalized(); day=m.math("SMOOTHSTEP_","") if False else m.ramp(dt.outputs["Value"],[(0,(.035,.05,.08,1)),(.10,(.09,.085,.10,1)),(.38,(.55,.38,.33,1)),(.75,(1,.77,.65,1)),(1,(1.0,.87,.77,1))]); fr=m.n("ShaderNodeLayerWeight"); m.put(fr,Blend=.12); a=m.n("ShaderNodeAddShader"); m.l(m.emit(m.mixc(1.0,c,day,"MULTIPLY"),1.25),a.inputs[0]); m.l(m.emit(lin("ffb9a0"),m.math("MULTIPLY",m.math("POWER",fr.outputs["Facing"],3),.10)),a.inputs[1]); thin=m.emit(lin("16365a"),.9)
    pm=m.out(m.mix(.18,a.outputs[0],thin)); bpy.ops.mesh.primitive_uv_sphere_add(segments=256,ring_count=128,radius=R,location=P); o=bpy.context.object; o.data.materials.append(pm); o.data.polygons.foreach_set("use_smooth",[True]*len(o.data.polygons)); tilt=(math.radians(-1),math.radians(19),0); o.rotation_euler=tilt; o.visible_shadow=True
    m=M("ring"); v=m.n("ShaderNodeVectorMath",operation="LENGTH"); m.l(m.coord(),v.inputs[0]); t=m.math("DIVIDE",m.math("SUBTRACT",v.outputs["Value"],R*1.30),R*.98); cv=m.n("ShaderNodeCombineXYZ"); m.l(t,cv.inputs[0]); fn=m.noise(60,10,.75,cv.outputs[0]); br=m.noise(7,4,.55,cv.outputs[0])
    G=lambda q:(q,q,q,1); edge=m.ramp(t,[(0,G(0)),(.03,G(.10)),(.24,G(.22)),(.27,G(.85)),(.60,G(1)),(.625,G(.04)),(.665,G(.04)),(.69,G(.62)),(.92,G(.5)),(.935,G(.02)),(.95,G(.35)),(1,G(0))]); al=m.math("MULTIPLY",m.math("MULTIPLY",edge,m.math("ADD",m.math("MULTIPLY",fn,.9),m.math("MULTIPLY",br,.55))),.92,True); tr=m.n("ShaderNodeBsdfTransparent"); df=m.n("ShaderNodeBsdfDiffuse"); m.l(m.ramp(br,[(.35,lin("b89a8c")),(.62,lin("f2e2d2"))]),df.inputs[0]); tl=m.n("ShaderNodeBsdfTranslucent"); tl.inputs[0].default_value=lin("e8cdbd"); q=m.n("ShaderNodeAddShader"); m.l(df.outputs[0],q.inputs[0]); m.l(tl.outputs[0],q.inputs[1])
    rm=m.out(m.mix(al,tr.outputs[0],q.outputs[0])); K=720; an=np.linspace(0,2*np.pi,K,endpoint=False); o=mesh("ring",[(r*math.cos(w),r*math.sin(w),0) for r in (R*1.29,R*2.29) for w in an],[(k,(k+1)%K,K+(k+1)%K,K+k) for k in range(K)],rm); o.location=P; o.rotation_euler=tilt; o.visible_shadow=False
    # Three ranges of real-looking mountains round the lagoon.
    massif(-60,4300,4300,900,1000,11,peakmat(300,7500,.86,170,330),((-.72,.55,.26),(-.42,.9,.24),(-.12,.52,.22),(.13,.62,.2),(.40,.78,.22),(.70,.95,.26)),1900,520)
    massif(-1080,1950,980,620,760,29,peakmat(200,6000,.62,100,300),((-.05,1.0,.62),(.48,.52,.4),(-.6,.7,.5)))
    massif(1230,2050,900,600,520,43,peakmat(200,6000,.62,90,270),((.18,1.0,.62),(-.42,.50,.4),(.7,.7,.4)))
    massif(-330,560,190,130,64,57,peakmat(100,4000,.5,14,400),((-.3,1.0,.7),(.4,.42,.5)),900,520,2.2)
    # The lagoon: clear at your feet, a mirror further out.
    m=M("water"); g=m.coord(); mp=m.n("ShaderNodeMapping"); m.l(g,mp.inputs[0]); mp.inputs["Scale"].default_value=(.8,1.25,1); dist=m.n("ShaderNodeCameraData").outputs["View Distance"]
    h=m.math("ADD",m.math("ADD",m.math("MULTIPLY",m.noise(.55,3,.5,mp.outputs[0]),1.0),m.math("MULTIPLY",m.noise(2.3,4,.5,mp.outputs[0],.4),.20)),m.math("MULTIPLY",m.noise(9,3,.5,mp.outputs[0]),.018)); calm=m.math("MULTIPLY",m.noise(.02,3,.5,g),1.5); u=m.n("ShaderNodeBump"); m.put(u,Distance=.12); m.l(m.math("MULTIPLY",calm,.20),u.inputs["Strength"]); m.l(h,u.inputs["Height"])
    gl=m.n("ShaderNodeBsdfGlossy"); m.put(gl,Roughness=.012); m.l(u.outputs[0],gl.inputs["Normal"]); rf=m.n("ShaderNodeBsdfRefraction"); m.put(rf,Roughness=0.0,IOR=1.33); m.l(u.outputs[0],rf.inputs["Normal"]); m.l(m.ramp(m.math("DIVIDE",dist,16),[(0,lin("c4ece8")),(.22,lin("74bcc0")),(.5,lin("2a7486")),(1,lin("0a3042"))]),rf.inputs[0]); f=m.n("ShaderNodeFresnel"); m.put(f,IOR=1.33); m.l(u.outputs[0],f.inputs["Normal"])
    o=mesh("water",[(-9000,-6,0),(9000,-6,0),(9000,9500,0),(-9000,9500,0)],[(0,1,2,3)],m.out(m.haze(m.mix(f.outputs[0],rf.outputs[0],gl.outputs[0]),700,8000,AIR,.5,.8))); o.visible_shadow=False
    nx,ny=500,500; X,Y=np.meshgrid(np.linspace(-1,1,nx),np.linspace(0,1,ny)); y=-1+Y**1.5*60; x=X*(4+1.4*(y+1)); z=np.array([bedz(a,b) for a,b in zip(x.ravel(),y.ravel())]); m=M("sand"); p=m.coord(); d=m.n("ShaderNodeBsdfPrincipled"); m.l(m.ramp(m.noise(9,12,.75,p),[(.3,lin("2c2b29")),(.7,lin("7d7468"))]),d.inputs["Base Color"]); m.put(d,Roughness=.8); u=m.n("ShaderNodeBump"); m.put(u,Strength=.8,Distance=.02); m.l(m.noise(60,6,.8,p),u.inputs["Height"]); m.l(u.outputs[0],d.inputs["Normal"]); mesh("bed",np.stack([x.ravel(),y.ravel(),z],1),grid(nx,ny),m.out(d.outputs[0])); stones(bedz)
    # Soft light from the open sky for the stones under water.
    l=bpy.data.lights.new("skylight","AREA"); l.energy=1150; l.size=14; l.color=lin("b9cfe6")[:3]; o=bpy.data.objects.new("skylight",l); o.location=(-3,3,9); o.visible_glossy=False; o.visible_camera=False; sc.collection.objects.link(o)
def eye(part):  # one camera for both screens: the lower one looks on down where the upper one ends
    camera((0,0,1.55),5.2 if part=="top" else -31.5,30 if part=="top" else 27)
place(); eye(which)
r=sc.render; r.engine="CYCLES"; r.resolution_x=W; r.resolution_y=H; r.filepath=OUT; r.image_settings.file_format="PNG"; r.image_settings.color_depth="8"
c=sc.cycles; c.samples=S; c.use_denoising=True; c.max_bounces=6; c.transparent_max_bounces=16; c.sample_clamp_indirect=4; c.use_adaptive_sampling=True; c.adaptive_threshold=.01
p=bpy.context.preferences.addons["cycles"].preferences
for t in ("OPTIX","CUDA"):
    try:
        p.compute_device_type=t; p.get_devices(); gp=[d for d in p.devices if d.type==t]
        for d in p.devices: d.use=d.type==t
        if gp: c.device="GPU"; print("on",gp[0].name,t); break
    except Exception as e: print(e)
sc.view_settings.view_transform="AgX"; sc.view_settings.look="AgX - High Contrast"; sc.view_settings.exposure=.55
bpy.ops.render.render(write_still=True); print("done",OUT)
