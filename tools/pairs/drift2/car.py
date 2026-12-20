import bpy as b, sys, pathlib
from mathutils import Matrix,Vector
root=pathlib.Path(__file__).parent
sys.path.insert(0,str(root))
from motion import *
b.ops.wm.read_factory_settings(use_empty=True)
with b.data.libraries.load(str(root/'turbo.blend'), link=False) as (src,dst):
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
s.cycles.samples=32
s.cycles.max_bounces=5
s.cycles.use_denoising=True
s.cycles.denoising_use_gpu=True
s.cycles.use_adaptive_sampling=True
s.cycles.adaptive_threshold=.055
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
env.image=b.data.images.load(str(root/'lago_disola_4k.hdr'))
tex=w.nodes.new('ShaderNodeTexCoord')
mapping=w.nodes.new('ShaderNodeMapping')
w.links.new(tex.outputs['Generated'],mapping.inputs[0])
mapping.inputs['Rotation'].default_value[2]=1.7
w.links.new(mapping.outputs[0],env.inputs[0])
w.links.new(env.outputs[0],w.nodes['Background'].inputs[0])
w.nodes['Background'].inputs[1].default_value=.92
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
bodypaint=mat('car paint',(.072,.102,.141),.27,.91,.94)
def pigment(m):
    n=m.node_tree
    sh=shader(m)
    sh.inputs['Coat Roughness'].default_value=.06
    sh.inputs['Coat IOR'].default_value=1.56
    pos=n.nodes.new('ShaderNodeTexCoord')
    dust=n.nodes.new('ShaderNodeTexNoise')
    dust.inputs['Scale'].default_value=720.
    dust.inputs['Detail'].default_value=2.
    n.links.new(pos.outputs['Object'],dust.inputs['Vector'])
    color=n.nodes.new('ShaderNodeValToRGB')
    ramp=color.color_ramp
    ramp.elements[0].color=(.027,.034,.052,1)
    ramp.elements[1].color=(.195,.224,.252,1)
    n.links.new(dust.outputs[0],color.inputs[0])
    # Granular salt and road dust close to the sills.
    sep=n.nodes.new('ShaderNodeSeparateXYZ')
    n.links.new(pos.outputs['Object'],sep.inputs[0])
    def op(name,a,b):
        node=n.nodes.new('ShaderNodeMath')
        node.operation=name
        for i,k in enumerate([a,b]):
            if isinstance(k,float):node.inputs[i].default_value=k
            else:n.links.new(k,node.inputs[i])
        return node.outputs[0]
    grime=op('MINIMUM',.71,op('MAXIMUM',0.,op('MULTIPLY',op('SUBTRACT',dust.outputs[0],op('ADD',.36,op('MULTIPLY',sep.outputs[2],.80))),2.34)))
    mix=n.nodes.new('ShaderNodeMixRGB')
    n.links.new(grime,mix.inputs[0])
    n.links.new(color.outputs[0],mix.inputs[1])
    mix.inputs[2].default_value=(.51,.54,.58,1.)
    n.links.new(mix.outputs[0],sh.inputs['Base Color'])
    n.links.new(op('SUBTRACT',.93,grime),sh.inputs['Metallic'])
    n.links.new(op('SUBTRACT',.98,grime),sh.inputs['Coat Weight'])
    orange=n.nodes.new('ShaderNodeBump')
    orange.inputs['Strength'].default_value=.105
    orange.inputs['Distance'].default_value=.00014
    n.links.new(dust.outputs[0],orange.inputs['Height'])
    n.links.new(orange.outputs[0],sh.inputs['Coat Normal'])
pigment(bodypaint)
glass=mat('windows',(.135,.171,.188),.047,.062,.27)
shader(glass).inputs['Transmission Weight'].default_value=.98
shader(glass).inputs['IOR'].default_value=1.47
lightglass=mat('headlights',(.87,.93,1.),.048,.0,.08)
shader(lightglass).inputs['Transmission Weight'].default_value=1.
shader(lightglass).inputs['IOR'].default_value=1.42
mat('front light',(.62,.85,1.),.2,.15,.3,14)
mat('trims',(.016,.017,.024),.3,.52)
mat('taillight',(1,.001,.002),.21,.06,.36,5)
mat('reflectors',(.52,.001,.001),.23,.65,.38,.27)
mat('Material.006',(.028,.036,.044),.28,.6)
mat('chrome',(.35,.38,.45),.23,.9)
rim=mat('Gunmetal',(.19,.18,.17),.25,.84,.5)
trim=mat('ChromeBadge',(.63,.66,.68),.2,.83)
objs=b.data.objects
def swap(o,m):
    o.data.materials.clear()
    o.data.materials.append(m)
swap(objs['Retopo_Text'],trim)
swap(objs['Retopo_Curve.001'],trim)
for name in ['front rims','back rims']:objs[name].material_slots[0].material=rim
for obj in list(s.objects):
    if obj.type=='MESH':
        transform=obj.matrix_world.copy()
        obj.parent=None
        obj.matrix_world=transform
b.context.view_layer.update()
for plate in ['number plate front','number plate back']:
    swap(objs[plate],mat('Plate satin',(.012,.014,.017),.33,.19))
# A pair of narrow, recessed radiator cores and a dark lip
fin=mat('Radiator',(.048,.057,.069),.41,.7)
for side in [-1,1]:
    for j in range(24):
        b.ops.mesh.primitive_cube_add(size=1,location=(side*(.393+.013*j),-2.295+.0046*j,.324))
        rib=b.context.object
        rib.scale=(.003,.009,.117)
        rib.data.materials.append(fin)
for n in ['headlight bottom cover','headlight base']:
    for slot in objs[n].material_slots:
        if slot.name=='reflectors':slot.material=fin
# Deep projector housings, diamond DRLs, exhaust lips
lamp=mat('Matrix',(.66,.84,1.),.07,.04,.22,29)
core=mat('Xenon',(.56,.78,1.),.18,.06,.12,4.)
def ellipsoid(pt,dims,material,rx=0.):
    b.ops.mesh.primitive_uv_sphere_add(segments=24,ring_count=14,radius=1,location=pt,rotation=(rx,0.,0.))
    o=b.context.object
    o.scale=dims
    o.data.materials.append(material)
    for face in o.data.polygons:face.use_smooth=True
for side in [-1,1]:
    for j in [-1,1]:
        for k in [-1,1]:
            ellipsoid((side*.664+j*.060,-1.936+.042*k+.018*j*side,.704+.054*k),(.029,.012,.014),lamp,-.63)
    ellipsoid((side*.664,-1.937,.704),(.044,.018,.042),core,-.63)
    ellipsoid((side*.214,1.996,.544),(.004,.003,.004),trim)
    ellipsoid((side*.21,-2.49,.444),(.004,.003,.004),trim)
b.context.view_layer.update()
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
    import bmesh
    for side in (-1,1) if name in ('Tire.001','front rims','brake') else (0,):
        part=mesh
        if side:
            bm=bmesh.new()
            bm.from_mesh(mesh)
            bmesh.ops.delete(bm,geom=[v for v in bm.verts if v.co.x*side<0],context='VERTS')
            part=b.data.meshes.new(name)
            for material in mesh.materials:part.materials.append(material)
            bm.to_mesh(part)
            bm.free()
        clone=b.data.objects.new(name if not side else name+str(side),part)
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
key=light('Sunrise rim',(-5,-4,2.4),(1,.48,.18),1200,5,.5)
fill=light('Sky edge',(3,-1,4),(.56,.74,1),240,6,1.3)
from fir import plants,spruce
fir_mesh=[]
for i in range(4):
    verts,colors=spruce(i,1)
    mesh=b.data.meshes.new('fir')
    mesh.from_pydata(verts.reshape(-1,3).tolist(),[],[(i*3,i*3+1,i*3+2) for i in range(len(verts))])
    mesh.materials.append(mat('pine'+str(i),(.019,.032,.048),.74,0.))
    mesh.materials.append(mat('rime'+str(i),(.41,.466,.57),.88,0.))
    for f,c in zip(mesh.polygons,colors):f.material_index=int(c>.56)
    fir_mesh.append(mesh)
woods=[]
for X,Y,Z,height,angle,i in plants():
    if abs(X)>38 or abs(Y+16)>52:continue
    o=b.data.objects.new('fir',fir_mesh[i])
    b.context.collection.objects.link(o)
    o.visible_camera=False
    o.scale=(height,)*3
    o.rotation_euler.z=angle
    woods.append((o,X,Y,Z))
b.ops.mesh.primitive_plane_add(size=140,location=(0,0,.0))
floor=b.context.object
floor.data.materials.append(mat('Albedo',(.53,.604,.74),.89,.0))
floor.visible_camera=False
b.ops.object.camera_add()
cam=s.camera=b.context.object
cam.data.sensor_fit='HORIZONTAL'
cam.data.sensor_width=36
def pose(t):
    x,y,yaw,eye,a,pitch,focal=shot(t)
    for tree,X,Y,Z in woods:tree.location=(X-x,Y-y,Z)
    cam.data.lens=focal*36/2256
    cam.location=(eye[0]-x,eye[1]-y,eye[2])
    cam.rotation_euler=Vector((cos(pitch)*sin(a),-cos(pitch)*cos(a),sin(pitch))).to_track_quat('-Z','Y').to_euler()
    body=Matrix.Rotation(yaw,4,'Z')
    for o,(side,name) in cars:
        xf=body
        if side or name in ('Tire.002','back rims'):
            off=Matrix.Translation((side*.803,.968 if not side else -1.478,.355))
            steer=Matrix.Rotation(-.34*sm((t-1.32)/.72)+.15*sm((t-2.67)/.94) if side else 0.,4,'Z')
            spin=0 if name=='brake' else 10.3*t/.355+(5*max(0,t-1.1) if not side else 0)
            xf=body@off@steer@Matrix.Rotation(spin,4,'X')@off.inverted()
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
