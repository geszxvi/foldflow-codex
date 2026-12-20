import bpy as b, sys, pathlib
from mathutils import Matrix,Vector
root=pathlib.Path(__file__).parent
sys.path.insert(0,str(root))
from motion import *
b.ops.wm.read_factory_settings(use_empty=True)
with b.data.libraries.load(str(root/'alt.blend'), link=False) as (src,dst):
    dst.objects=src.objects
for o in dst.objects:
    if o:b.context.collection.objects.link(o)
b.context.view_layer.update()
s=b.context.scene
r=s.render
r.engine='CYCLES'
p=b.context.preferences.addons['cycles'].preferences
p.compute_device_type='OPTIX'
p.refresh_devices()
for d in p.devices:d.use=(d.type=='OPTIX')
assert any(d.use for d in p.devices)
s.cycles.device='GPU'
s.cycles.samples=56
s.cycles.max_bounces=5
s.cycles.use_denoising=True
s.cycles.denoising_use_gpu=True
s.cycles.use_adaptive_sampling=True
s.cycles.adaptive_threshold=.032
s.cycles.sample_clamp_indirect=4
s.cycles.seed=817
r.use_persistent_data=True
r.fps=60
r.resolution_x,r.resolution_y=2256,2520
r.image_settings.file_format='PNG'
r.image_settings.color_mode='RGBA'
r.image_settings.compression=23
r.film_transparent=True
s.view_settings.view_transform='AgX'
s.view_settings.look='AgX - Medium High Contrast'
s.world=b.data.worlds.new("Alpine light")
s.world.use_nodes=True
w=s.world.node_tree
env=w.nodes.new('ShaderNodeTexEnvironment')
env.image=b.data.images.load(str(root/'stierberg_sunrise_4k.hdr'))
tex=w.nodes.new('ShaderNodeTexCoord')
mapping=w.nodes.new('ShaderNodeMapping')
w.links.new(tex.outputs['Generated'],mapping.inputs[0])
mapping.inputs['Rotation'].default_value[2]=1.35
w.links.new(mapping.outputs[0],env.inputs[0])
forest=w.nodes.new('ShaderNodeTexEnvironment')
forest.image=b.data.images.load(str(root/'snowy_forest_path_01_4k.hdr'))
forestMap=w.nodes.new('ShaderNodeMapping')
w.links.new(tex.outputs['Generated'],forestMap.inputs[0])
w.links.new(forestMap.outputs[0],forest.inputs[0])
woodsMix=w.nodes.new('ShaderNodeMixRGB')
woodsMix.inputs[0].default_value=.24
w.links.new(env.outputs[0],woodsMix.inputs[1])
w.links.new(forest.outputs[0],woodsMix.inputs[2])
w.links.new(woodsMix.outputs[0],w.nodes['Background'].inputs[0])
w.nodes['Background'].inputs[1].default_value=1.36
def mat(name,c,rough,metal,coat=0.,light=0.):
    m=b.data.materials.get(name) or b.data.materials.new(name)
    m.use_nodes=True
    n=m.node_tree
    n.nodes.clear()
    sh=n.nodes.new('ShaderNodeBsdfPrincipled')
    n.links.new(sh.outputs[0],n.nodes.new('ShaderNodeOutputMaterial').inputs[0])
    for key,v in [('Base Color',(*c,1)),('Roughness',rough),('Metallic',metal),('Coat Weight',coat),('Coat Roughness',.085),('Emission Color',(*c,1)),('Emission Strength',light)]:sh.inputs[key].default_value=v
    return m
def shader(m):
    return next(n for n in m.node_tree.nodes if n.type=='BSDF_PRINCIPLED')
b.data.objects['Roundcube.005'].hide_render=True
b.data.objects['volume glass.002'].hide_render=True
for name in ['plate back.002','plate back back.002','Text.011','Text.001','EDITABLE TEXT - NATION.004','EDITABLE TEXT - NATION.001']:
    b.data.objects[name].hide_render=True
caliper=mat('Rouge',(.56,.012,.003),.26,.42,.7)
mat('rims.001',(.14,.155,.16),.24,.76,.55)
paint=mat('Material.022',(.069,.075,.09),.254,.89,.97)
glass=mat('glasss.004',(.329,.382,.406),.038,.024,.042)
shader(glass).inputs['Transmission Weight'].default_value=.986
shader(glass).inputs['IOR'].default_value=1.47
def winter(m):
    sh=shader(m)
    n=m.node_tree
    def connect(a,b):n.links.new(a,b)
    def op(name,a,b):
        f=n.nodes.new('ShaderNodeMath')
        f.operation=name
        for pin,v in zip(f.inputs,[a,b]):
            if isinstance(v,float):pin.default_value=v
            else:connect(v,pin)
        return f.outputs[0]
    pos=n.nodes.new('ShaderNodeTexCoord').outputs['Object']
    z=n.nodes.new('ShaderNodeSeparateXYZ')
    connect(pos,z.inputs[0])
    def grit(k):
        q=n.nodes.new('ShaderNodeTexNoise')
        q.inputs['Scale'].default_value=k
        q.inputs['Detail'].default_value=3.0
        q.inputs['Roughness'].default_value=.72
        connect(pos,q.inputs[0])
        return q.outputs[0]
    thin=grit(118.)
    shape=grit(6.7)
    noise=op('ADD',thin,op('MULTIPLY',shape,.64))
    salt=op('MINIMUM',1.,op('MAXIMUM',0.,op('MULTIPLY',op('SUBTRACT',noise,op('ADD',.542,op('MULTIPLY',z.outputs[2],1.27))),2.9)))
    tint=n.nodes.new('ShaderNodeMixRGB')
    tint.inputs[1].default_value=(.133,.134,.139,1.)
    tint.inputs[2].default_value=(.45,.49,.52,1.)
    connect(salt,tint.inputs[0])
    connect(tint.outputs[0],sh.inputs['Base Color'])
    connect(op('SUBTRACT',.96,op('MULTIPLY',.93,salt)),sh.inputs['Metallic'])
    connect(op('SUBTRACT',.94,op('MULTIPLY',.94,salt)),sh.inputs['Coat Weight'])
    connect(op('ADD',.249,op('MULTIPLY',.46,salt)),sh.inputs['Roughness'])
    sh.inputs['Coat Roughness'].default_value=.057
    bump=n.nodes.new('ShaderNodeBump')
    bump.inputs['Strength'].default_value=.14
    bump.inputs['Distance'].default_value=.00018
    connect(thin,bump.inputs['Height'])
    connect(bump.outputs[0],sh.inputs['Coat Normal'])
winter(paint)
for name in ['caliper front.001','caliper front.002']:
    b.data.objects[name].material_slots[0].material=caliper
for m in b.data.materials:
    if m.name in ['emmi.001','tailligt_head light.001','tailligt.003','tailligt_emired.004','tailligt_emired.003','taillight.001']:
        for node in m.node_tree.nodes:
            if node.type=='EMISSION':
                node.inputs['Strength'].default_value=15. if m.name in ['emmi.001','tailligt_head light.001','tailligt.003'] else 8.
for o in list(s.objects):
    if o.type=='MESH':
        transform=o.matrix_world.copy()
        o.parent=None
        o.matrix_world=transform
b.context.view_layer.update()
# Remove static test swatches and bake evaluated objects only.
# Freeze evaluated topology once so subdivisions, mirror and lattice are not rebuilt per frame.
dg=b.context.evaluated_depsgraph_get()
cars=[]
for o in list(s.objects):
    if o.type not in ('MESH','FONT') or o.hide_render: continue
    mesh=b.data.meshes.new_from_object(o.evaluated_get(dg))
    m=o.matrix_world.copy()
    mesh.transform(m)
    name=o.name
    o.hide_render=True
    o.name='original_'+name
    if name=='bwheels.002':
        import bmesh
        mesh.materials[9]=caliper
        # Caliper and suspension stay stationary.
        for fixed in [True,False]:
            bm=bmesh.new()
            bm.from_mesh(mesh)
            bmesh.ops.delete(bm,geom=[p for p in bm.faces if (p.material_index in (9,10,11,12,13,14,15,33,34,35,37))!=fixed],context='FACES')
            part=b.data.meshes.new('back')
            for m in mesh.materials:part.materials.append(m)
            bm.to_mesh(part)
            bm.free()
            clone=b.data.objects.new('back',part)
            b.context.collection.objects.link(clone)
            cars.append((clone,(0,'uprights' if fixed else name)))
        continue
    side=1 if name in ('f.l.wheel.002','caliper front.001') else -1 if name in ('f.r.wheel.002','caliper front.002') else 0
    clone=b.data.objects.new(name,mesh)
    b.context.collection.objects.link(clone)
    cars.append((clone,(side,name)))
print('Faces',sum(len(o.data.polygons) for o,m in cars))
def light(name,xyz,col,power,size,h):
    b.ops.object.light_add(type='AREA',location=xyz)
    o=b.context.object
    o.name=name
    o.data.energy=power
    o.data.color=col
    o.data.shape='RECTANGLE'
    o.data.size=size
    o.data.size_y=h
    o.rotation_euler=(Vector((0,0,.7))-o.location).to_track_quat('-Z','Y').to_euler()
    return o
key=light('Warm backlight',(-5,-6,2.1),(1,.51,.24),310,3,.24)
woods=[]
b.ops.mesh.primitive_plane_add(size=90,location=(0,0,.002))
floor=b.context.object
floor.data.materials.append(mat('Albedo',(.33,.391,.49),.69,.06))
floor.visible_camera=False
b.ops.object.camera_add()
cam=s.camera=b.context.object
cam.data.sensor_fit='HORIZONTAL'
cam.data.sensor_width=36
def pose(t):
    x,y,yaw,eye,a,pitch,focal=shot(t)
    forestMap.inputs['Rotation'].default_value[2]=.04+t*.34
    cam.data.lens=focal*36/2256
    cam.location=(eye[0]-x,eye[1]-y,eye[2])
    cam.rotation_euler=Vector((cos(pitch)*sin(a),-cos(pitch)*cos(a),sin(pitch))).to_track_quat('-Z','Y').to_euler()
    body=Matrix.Rotation(yaw,4,'Z')@Matrix.Translation((0,-.268,0))
    for o,(side,name) in cars:
        xf=body
        if side or name=='bwheels.002':
            off=Matrix.Translation((side*.80,1.23465 if not side else -1.202,.35914 if not side else .342))
            steer=Matrix.Rotation(steering(t) if side else 0.,4,'Z')
            spin=0 if 'caliper' in name else (10.3*t+.019*max(0,t-.7)**3+side*.8*yaw)/(.342 if side else .360)+(0 if side else 6*max(0.,t-1.16)**2/(.6+max(0.,t-1.16)))
            xf=body@off@steer@Matrix.Rotation(spin,4,'X')@off.inverted()
        elif name!='uprights':
            load=sm((t-.62)/1.19)
            pivot=Matrix.Translation((0,0,.32))
            xf=xf@pivot@Matrix.Rotation(-.012*load,4,'Y')@Matrix.Rotation(.009*exp(-((t-1.35)/.56)**2)-.005*load,4,'X')@pivot.inverted()
        o.matrix_world=xf
args=sys.argv[sys.argv.index('--')+1:]
out=root/args[0]
out.mkdir(exist_ok=True)
r.resolution_percentage=int(args[1])
r.use_border=True
r.use_crop_to_border=True
r.border_min_y=.18
r.border_max_y=.59
for i in list(map(int,args[2:])) or frames():
    path=out/f'{i}.png'
    if path.exists():continue
    pose(clock(i))
    r.filepath=str(out/'now.png')
    b.ops.render.render(write_still=True)
    (out/'now.png').replace(path)
    print('FRAME',i,flush=True)
