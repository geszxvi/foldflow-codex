"""Calibre: a skeleton movement built at the origin, dial facing +Z.
blender -b --factory-startup --python-exit-code 1 --python calibre.py -- <folder>
"""
import bpy as b, sys, os, math
from math import sin,cos,pi,tau,atan2
from mathutils import Vector
from pathlib import Path
out=Path(sys.argv[sys.argv.index('--')+1]).resolve()
out.mkdir(parents=True,exist_ok=True)
b.ops.wm.read_factory_settings(use_empty=True)
sc=b.context.scene
sc.render.engine='CYCLES'
sc.render.resolution_percentage=100
sc.render.resolution_x,sc.render.resolution_y=2256,2520
sc.render.fps=60
sc.frame_start,sc.frame_end=1,321
sc.cycles.max_bounces=4
sc.cycles.diffuse_bounces=1
sc.cycles.glossy_bounces=3
sc.cycles.sample_clamp_indirect=7
sc.cycles.blur_glossy=.35
sc.view_settings.view_transform='AgX'
sc.view_settings.look='AgX - Medium High Contrast'
sc.view_settings.exposure=-.52
sc.render.use_motion_blur=True
sc.render.motion_blur_shutter=.22
def link(name,data=None,parent=None,x=0,y=0,z=0,a=0):
    ob=b.data.objects.new(name,data)
    sc.collection.objects.link(ob)
    ob.parent=parent
    ob.location=x,y,z
    ob.rotation_euler.z=a
    return ob

def material(name,color,rough=.25,metal=1,brush=0,emit=0):
    m=b.data.materials.new(name)
    tree=m.node_tree
    def node(t):return tree.nodes.new('ShaderNode'+t)
    wire=tree.links.new
    s=tree.nodes['Principled BSDF']
    def setv(k,v):s.inputs[k].default_value=v
    setv('Base Color',(*color,1))
    setv('Metallic',metal)
    setv('Roughness',rough)
    if emit:
        setv('Emission Color',(*color,1))
        setv('Emission Strength',emit)
    if brush:
        tex=node('TexCoord')
        mult=node('VectorMath');mult.operation='MULTIPLY'
        mult.inputs[1].default_value=(3,130,25) if brush==1 else (82,82,82)
        wire(tex.outputs['Object'],mult.inputs[0])
        noise=node('TexNoise');noise.inputs['Scale'].default_value=1
        noise.inputs['Detail'].default_value=1.5
        wire(mult.outputs[0],noise.inputs[0])
        r=node('MapRange')
        r.inputs[3].default_value=rough-.13
        r.inputs[4].default_value=rough+.16
        wire(noise.outputs[0],r.inputs[0]);wire(r.outputs[0],s.inputs['Roughness'])
        if brush==1:
            setv('Anisotropic',.42)
    return m
gold=material('18k champagne',(.87,.488,.172),.196,1,1)
bright=material('Diamond cut edges',(1,.64,.29),.115)
rose=material('Copper',(.66,.219,.075),.235,1,1)
steel=material('Palladium',(.61,.71,.83),.2,1,1)
silver=material('Mirror',(.8,.87,1),.115)
titan=material('Brushed tantalum',(.088,.121,.174),.28,.96,1)
gun=material('Gunmetal',(.043,.058,.081),.25,.98,2)
black=material('Carbon',(.009,.013,.022),.41,.84,2)
deep=material('Recess',(.002,.003,.006),.53,.1)
blue=material('Thermal blue',(.017,.095,.345),.18,.92)
ruby=material('Synthetic ruby',(.31,.0004,.018),.155,.87,0,.15)
red=material('Ruby crown',(.67,.001,.024),.092,.42,0,.09)
crystal=red.node_tree.nodes['Principled BSDF']
crystal.inputs['Coat Weight'].default_value=.38
crystal.inputs['Coat Roughness'].default_value=.045
crystal.inputs['Transmission Weight'].default_value=.56
crystal.inputs['IOR'].default_value=1.77
lume=material('Ceramic',(.79,.875,.95),.21,.35,0,.52)

# Reflected strip boxes. Only glossy rays see the moving highlights.
world=b.data.worlds.new('Silk studio')
sc.world=world
tree=world.node_tree
def node(t):return tree.nodes.new('ShaderNode'+t)
wire=tree.links.new
v=node('TexCoord').outputs['Generated']
def op(kind,a,d):
    k=node('Math');k.operation=kind
    if isinstance(a,(int,float)):k.inputs[0].default_value=a
    else:wire(a,k.inputs[0])
    if isinstance(d,(int,float)):k.inputs[1].default_value=d
    else:wire(d,k.inputs[1])
    return k.outputs[0]
def strip(axis,center,width):
    dp=node('VectorMath');dp.operation='DOT_PRODUCT'
    dp.inputs[1].default_value=Vector(axis).normalized()
    wire(v,dp.inputs[0])
    x=op('SUBTRACT',dp.outputs[1],center)
    return op('POWER',2.71828,op('MULTIPLY',op('MULTIPLY',x,x),-1/width**2))
col=None
for axis,c,w,tone in [
    ((.84,.54,.15),-.32,.135,(3.4,4.2,6.1)),
    ((.84,.54,.15),-.55,.023,(7,8,11)),
    ((.84,.54,.15),.53,.068,(6.8,5.6,4.8)),
    ((.84,.54,.15),.64,.018,(4,3.8,3.2)),
    ((-.52,.81,.15),.02,.121,(1.27,1.55,2.08)),
    ((-.62,.73,.02),.39,.041,(3.2,5.6,8.5)),
    ((-.32,.84,.1),-.74,.12,(7,3.1,1.2)),
    ((.24,.12,.89),-.73,.084,(.42,.66,1.3))]:
    scale=node('VectorMath');scale.operation='SCALE'
    scale.inputs[0].default_value=tone
    wire(strip(axis,c,w),scale.inputs['Scale'])
    if col is None:col=scale.outputs[0]
    else:
        add=node('VectorMath');add.operation='ADD'
        wire(col,add.inputs[0]);wire(scale.outputs[0],add.inputs[1]);col=add.outputs[0]
bg=tree.nodes['Background'];wire(col,bg.inputs[0])
bg.inputs[1].default_value=.84

def polar(r,a):return (r*cos(a),r*sin(a))
def mesh(name,verts,faces,mat,p,x,y,z,a,bevel,edge=None,smooth=False):
    data=b.data.meshes.new(name)
    data.from_pydata(verts,[],faces)
    data.materials.append(mat)
    if smooth:
        for f in data.polygons:f.use_smooth=True
    ob=link(name,data,p,x,y,z,a)
    if bevel:
        m=ob.modifiers.new('Chamfer','BEVEL')
        m.width=bevel;m.segments=3;m.limit_method='ANGLE';m.angle_limit=.34
        m.harden_normals=True
        if edge:
            data.materials.append(edge)
            m.material=1
        n=ob.modifiers.new('Machining','WEIGHTED_NORMAL');n.keep_sharp=True
    return ob

def solid(pts,h,mat,p=None,x=0,y=0,z=0,a=0,bv=.012,edge=None,name='Blade'):
    n=len(pts)
    v=[(u,w,t) for t in (0,h) for u,w in pts]
    f=[tuple(reversed(range(n))),tuple(range(n,2*n))]
    f += [(i,(i+1)%n,n+(i+1)%n,n+i) for i in range(n)]
    return mesh(name,v,f,mat,p,x,y,z,a,bv,edge)
def band(p,r,R,z,h,mat,bv=.012,x=0,y=0,a=0,arc=tau,edge=None,n=0,points=None):
    if not n:n=max(36,min(300,int(65*R)))
    closed=arc==tau
    if points is None:points=[(arc*i/n,R) for i in range(n+int(not closed))]
    v=[]
    for t,rr in points:
        for rad,d in ((r,0),(rr,0),(rr,h),(r,h)):
            v.append((*polar(rad,t),d))
    f=[]
    for i in range(len(points)-int(not closed)):
        j=4*((i+1)%len(points))
        for k in range(4):
            q=(k+1)%4
            f.append((i*4+k,j+k,j+q,i*4+q))
    if not closed:
        f+=[(0,1,2,3),tuple(range(len(v)-1,len(v)-5,-1))]
    return mesh('Ring',v,f,mat,p,x,y,z,a,bv,edge)
def disk(p,R,z,h,mat,bv=.009,x=0,y=0,edge=None,n=60):
    return solid([polar(R,tau*i/n) for i in range(n)],h,mat,p,x,y,z,0,bv,edge,'Boss')
def bar(p,r,R,w,z,h,ang,m,bv=.008,edge=None,w2=None):
    w*=.5;u=w if w2 is None else .5*w2
    return solid([(r,-w),(R,-u),(R,u),(r,w)],h,m,p,0,0,z,ang,bv,edge)
def screw(p,x,y,z,r,a):
    disk(p,r*1.14,z,.019,deep,.005,x,y)
    disk(p,r,z+.013,.044,steel,.012,x,y,silver)
    s=link('Slot',None,p,x,y,z+.056,a)
    bar(s,-r*.87,r*.87,r*.31,0,.002,0,deep,0)
    bar(s,-r*.82,r*.82,r*.085,.002,.001,0,black,0)
def jewel(p,x,y,z,r):
    j=link('Chaton',None,p,x,y,z)
    disk(j,r*1.1,0,.06,black,.012)
    band(j,.59*r,r,.027,.077,gold,.013,edge=bright,n=64)
    band(j,.70*r,.78*r,.102,.008,rose,.002,n=64)
    disk(j,.615*r,.051,.056,ruby,.009)
    band(j,.35*r,.589*r,.102,.037,red,.014,n=16)
    disk(j,.34*r,.103,.035,red,.009)
    disk(j,.168*r,.132,.032,silver,.009)
    disk(j,.1*r,.164,.001,gun,0,n=24)
def coin(p,r,z,h,N,ang,arc,mat,width=.012):
    # Repeated engraved radial lines on one mesh.
    v=[];f=[]
    for i in range(N):
        a=ang+arc*i/N
        start=len(v)
        v.extend([(*polar(d,a+e),z) for d,e in [(r,-width/r),(r+h,-width/(r+h)),(r+h,width/(r+h)),(r,width/r)]])
        f.append(tuple(range(start,start+4)))
    mesh('Graining',v,f,mat,p,0,0,0,0,0)
# All rotating assemblies are keyed from a common drive angle.
base=link('Calibre')
cy=-.48
train=link('Train',None,base,0,cy)
drives=[]
def wheel(p,x,y,z,N,module,rot,ratio,mat,spokes=5):
    r=.5*module*N
    axle=link('Pinion %d'%N,None,p,x,y,z)
    drives.append((axle,rot,ratio))
    teeth=[(tau*(i+t)/N,r+d*module) for i in range(N)
       for t,d in [(-.5,-1.2),(-.32,-1.2),(-.22,.31),(-.124,.94),(.124,.94),(.22,.31),(.32,-1.2)]]
    rim=r-module*1.35-r*.085
    h=.125
    lip=bright if mat in (gold,rose) else silver
    band(axle,rim,r,0,h,mat,module*.086,edge=lip,points=teeth)
    band(axle,rim-.007,rim+.033*r,.022,h,mat,.009,edge=lip)
    band(axle,rim+.042*r,rim+.054*r,h,.006,gun,.001)
    for i in range(spokes):
        a=tau*i/spokes
        bar(axle,.1*r,rim+.025,.137*r,.023,.084,a,mat,.016,lip,.076*r)
    disk(axle,.23*r,0,.16,mat,.018,edge=lip)
    band(axle,.153*r,.186*r,.154,.014,gun,.004)
    disk(axle,.127*r,.16,.063,steel,.016)
    return axle

# Guilloche base and stepped outer chapter ring.
disk(base,10,-1.2,.23,black,.03,n=256)
for i in range(90):
    band(base,1.6+i*.08,1.631+i*.08,-.97,.016,gun,.006,n=196)
for r,R,z,h,m in [(4.91,7.81,-.83,.32,titan),(5.27,5.46,-.45,.42,gold),(5.43,7.8,-.4,.51,black),
                   (5.53,5.81,.11,.08,titan),(5.83,6.04,.11,.16,gun),(6.08,6.18,.11,.19,steel),
                   (6.2,6.8,.11,.23,titan),(6.8,8.4,.1,.25,black)]:
    band(base,r,R,z,h,m,.026)
coin(base,6.24,.343,.52,540,0,tau,black,.013)
# Auxiliary wheels below the main train, visible through its apertures.
for i,(x,y,r) in enumerate([(0,3.8,1.83),(-2.87,.31,1.44),(2.6,1,1.16),(.74,-2.35,1.72),(-2.76,-3.3,1.14)]):
    wheel(base,x,y,-.61,46,2*r/46,.91*i,(-1)**i*.46,titan if i%2==0 else rose,7)
# Axle pitch and phase ensure teeth meet opposing gaps.
M=.082
D=50
wheel(train,0,0,-.17,D,M,0,1,gold,6)
sat=[]
for i,(N,a,m) in enumerate([(40,1.94,gold),(28,.95,steel),(37,.09,gold),(35,-.96,rose),(30,-1.81,steel),(39,-2.85,gold)]):
    x,y=polar((D+N)*M*.5,a)
    phase=a+pi-((.5-D*a/tau)*tau/N)
    sat.append((x,y))
    wheel(train,x,y,-.17,N,M,phase,-D/N,m,5 if i%2 else 6)
    disk(train,.22,.032,.14,gun,.026,x,y,silver)
    jewel(train,x,y,.177,.176)
    if i in (0,1,3,5):
        wheel(train,x,y,.32,24,.056,phase,-D/N,steel if i%2==0 else gold,6)
        screw(train,x,y,.518,.127,i)
# Static skeleton plates, bevelled gold edges and blued fixings.
for i,(x,y) in enumerate(sat):
    a=atan2(y,x)
    rr=math.hypot(x,y)
    p=link('Flying bridge',None,train,0,0,0,a)
    bar(p,rr,5.65,.53,.092,.17,0,gun,.038,steel,1.38)
    band(p,.215,.34,.092,.165,titan,.021,rr,0,edge=steel,n=64)
    bar(p,rr+.36,5.48,.055,.264,.017,0,gold,.005,None,.19)
    for k in (-1,1):
        screw(p,4.62,k*.26,.267,.098,i+.67*k)
for r,R,z,h,m in [(4.94,5.44,.36,.19,gun),(4.89,4.96,.4,.19,bright),(4.99,5.34,.542,.038,black),
                  (5.39,5.47,.39,.22,steel),(5.47,5.55,.29,.26,gun)]:
    band(base,r,R,z,h,m,.013)
coin(base,5.06,.583,.235,300,0,tau,titan,.009)
for i in range(60):
    a=i*tau/60
    if i%5==0:
        bar(base,4.81,5.35,.142,.59,.056,a,gold,.016,bright,.186)
        bar(base,4.86,5.29,.062,.648,.008,a,lume,.003)
    else:
        bar(base,5.13,5.34,.039,.593,.018,a,steel,.003)
# Counterweight with receding concentric fluting.
rotor=link('Winding crescent',None,train)
for deg,r,R,z,h,m in [(138,3.91,4.82,.645,.19,gold),(136,3.99,4.74,.824,.036,titan),
                        (132,4.10,4.65,.857,.028,gun),(129,4.16,4.58,.886,.011,black)]:
    arc=math.radians(deg)
    band(rotor,r,R,z,h,m,.015,a=-arc/2,arc=arc,edge=bright if m==gold else steel,n=192)
coin(rotor,4.17,.899,.40,210,-1.104,2.208,titan,.012)
for side in [-1,1]:
    for k in (0,1):
        x,y=polar(4.37,side*(1.09-.098*k))
        screw(rotor,x,y,.9,.13,side+.35*k)
    a=.968*side
    bar(rotor,2.32,4,.28,.66,.149,a,gun,.025,steel,.50)
    bar(rotor,2.31,4,.036,.811,.012,a,bright,.004)
band(rotor,2.18,2.39,.66,.144,gun,.035,edge=steel)
# Twin sliding covers. The open space behind them is filled by the gear train.
gates=[]
for i in (0,1):
    p=link('Split bridge',None,train,0,0,0,pi*i);gates.append(p)
    for r,R,z,h,m in [(2.12,3.08,.96,.175,titan),(2.16,3.026,1.13,.061,gun),
                       (2.31,2.97,1.187,.036,black),(2.97,3.014,1.19,.028,gold),(2.17,2.234,1.19,.043,gold)]:
        band(p,r,R,z,h,m,.018,a=-.90,arc=1.8,n=118,edge=bright if m==gold else None)
    coin(p,2.34,1.225,.59,142,-.875,1.75,gun,.011)
    for sgn in (-1,1):
        for j in [0,1]:
            x,y=polar(2.62,sgn*(.789-j*.162))
            screw(p,x,y,1.232,.119,.44+j)
    bar(p,2.62,4.96,.54,.998,.27,0,gun,.044,steel,.24)
    bar(p,2.84,4.84,.086,1.267,.018,0,rose,.007,bright,.025)
    disk(p,.378,1.21,.1,titan,.026,2.62,0,silver)
    jewel(p,2.62,0,1.313,.276)

# Escapement, balance rim, sapphire spring and the outer carriage.
for r,R,z,h,m in [(1.74,2.06,.23,.17,black),(1.83,2.09,.399,.09,titan),(2.017,2.067,.49,.034,gold),
                   (1.84,1.957,.49,.031,gun),(1.717,1.804,.35,.226,steel)]:
    band(train,r,R,z,h,m,.016)
coin(train,1.86,.525,.077,180,0,tau,steel,.009)
for i in range(12):
    x,y=polar(1.923,i*tau/12)
    screw(train,x,y,.531,.067,.9*i)
balance=link('Balance wheel',None,train)
band(balance,1.382,1.61,.39,.205,gold,.035,edge=bright)
band(balance,1.433,1.555,.591,.022,rose,.007)
for i in range(12):
    a=i*tau/12
    x,y=polar(1.51,a)
    if i%3==0:
        bar(balance,.1,1.42,.24,.411,.13,a,gold,.023,bright,.117)
        screw(balance,x,y,.615,.101,a)
    else:
        disk(balance,.103,.609,.056,bright,.012,x,y)
        disk(balance,.056,.664,.006,gun,.002,x,y)
disk(train,.36,.38,.35,rose,.04,edge=bright)
# Spring with its outer endpoint anchored to the plate.
cu=b.data.curves.new('Tempered hairspring','CURVE')
cu.dimensions='3D';cu.bevel_depth=.019;cu.bevel_resolution=2;cu.resolution_u=1
sp=cu.splines.new('POLY');sp.points.add(839)
cu.materials.append(blue)
spring=link('Spiral',cu,train,0,0,.78)
def spiral(point,i,angle):
    t=i/839
    point.co=(*polar(.23+1.116*t,8*tau*t+angle*(1-t)),0,1)
for i,pt in enumerate(sp.points):spiral(pt,i,0)
spring.shape_key_add(name='Basis')
for k in [-1,1]:
    shape=spring.shape_key_add(name='Wound'+str(k))
    for i,pt in enumerate(shape.data):
        t=i/839
        pt.co=(*polar(.23+1.116*t,8*tau*t+1.3*k*(1-t)),0)
disk(train,.072,.69,.14,gold,.012,1.35,0)
cage=link('Three swept arms',None,train)
band(cage,1.67,1.81,.863,.124,steel,.018,edge=silver)
band(cage,1.72,1.753,.989,.005,gun,.001)
for i in range(3):
    a=tau*i/3
    for z,h,m,width in [(.879,.159,steel,.155),(1.038,.017,gun,.104),(1.055,.009,gold,.026)]:
        def path(t,k):
            r=.242+1.51*t
            return polar(r,a+.44*sin(2.82*t)+.34*t+k*width*(.63+.37*cos(tau*t))/r)
        pts=[path(j/50,-1) for j in range(51)]+[path(j/50,1) for j in range(50,-1,-1)]
        solid(pts,h,m,cage,0,0,z,0,min(h*.31,.018),silver if m==steel else None)
    x,y=polar(1.731,a+.44*sin(2.82)+.34)
    disk(cage,.164,.97,.086,steel,.018,x,y,silver)
    screw(cage,x,y,1.06,.098,a)
disk(cage,.446,.866,.203,gun,.036,edge=silver)
jewel(cage,0,0,1.07,.353)
camera=b.data.cameras.new('Macro')
cam=link('Probe lens',camera)
sc.camera=cam
camera.lens=64
camera.sensor_height=30.8
camera.sensor_fit='VERTICAL'
camera.dof.use_dof=True
camera.dof.aperture_fstop=.105
camera.dof.aperture_blades=9
def smooth(x):
    x=max(0,min(1,x))
    return x*x*x*(10-15*x+6*x*x)
def keyrot(o,v,i):
    o.rotation_euler.z=v
    o.keyframe_insert('rotation_euler',index=2,frame=i)
for i in range(1,322):
    # Put the drive into a smooth coast for the last second.
    f=min(1,(i-1)/313)
    u=max(0,(f-.69)/.31)
    t=f-.31*(u**3-.5*u**4)
    t/=.845
    split=smooth((t-.404)/.45)
    release=smooth(t/.48)
    drive=1.37*t+.53*release+1.35*split
    for ob,a,d in drives:keyrot(ob,a+d*drive,i)
    keyrot(rotor,1.14-1.34*release-2.36*split-.52*t,i)
    keyrot(cage,-.42+1.26*drive,i)
    osc=sin(5*tau*t+.25)*(1-.42*smooth((t-.81)/.19))
    keyrot(balance,1.25*osc,i)
    for k in [-1,1]:
        shape=cu.shape_keys.key_blocks['Wound'+str(k)]
        shape.value=max(0,osc*k)
        shape.keyframe_insert('value',frame=i)
    for k,gate in enumerate(gates):
        gate.location.x=(1-2*k)*(1.12*split)
        gate.keyframe_insert('location',index=0,frame=i)
        keyrot(gate,pi*k+.235-.38*split,i)
    ang=-.41+.67*t+.25*sin(t*1.65*pi)
    base.rotation_euler.z=ang;base.keyframe_insert('rotation_euler',frame=i)
    target=Vector((.14*sin(t*tau),.19+.23*cos(t*pi),.71))
    ray=Vector((-.38+.58*t,.34-.54*t-.17*sin(t*pi),1)).normalized()
    dist=19.9+2.35*split-.94*sin(t*pi)
    cam.location=target+ray*dist
    cam.rotation_euler=Vector((0,0,1)).rotation_difference(ray).to_euler()
    camera.dof.focus_distance=dist-.27
    camera.dof.keyframe_insert('focus_distance',frame=i)
    cam.keyframe_insert('location',frame=i)
    cam.keyframe_insert('rotation_euler',frame=i)
sc.frame_set(113)
b.ops.wm.save_as_mainfile(filepath=str(out/'calibre.blend'))
