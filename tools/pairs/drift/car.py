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
s.cycles.samples=28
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
r.image_settings.compression=8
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
mat('car paint',(.072,.093,.122),.24,.84,1.)
mat('windows',(.015,.021,.029),.10,.32,.6)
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
objs['number plate back'].hide_render=True
b.ops.object.text_add(location=(0,2.001,.541),rotation=(pi/2,0,pi))
text=b.context.object
text.data.body='911'
text.data.align_x='CENTER'
text.data.align_y='CENTER'
text.data.size=.085
text.data.shear=.19
text.data.extrude=.002
text.data.materials.append(trim)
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
key=light('Sunrise rim',(-4,-2,3),(1,.57,.30),790,5,.36)
fill=light('Sky edge',(3,-1,4),(.56,.74,1),410,6,1.3)
b.ops.object.camera_add()
cam=s.camera=b.context.object
cam.data.sensor_fit='HORIZONTAL'
cam.data.sensor_width=36
def pose(t):
    x,y,yaw,eye,a,pitch,focal=shot(t)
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
r.border_min_y=.19
r.border_max_y=.64
for i in list(map(int,args[2:])) or frames():
    path=out/f'{i}.png'
    if path.exists():continue
    pose(clock(i))
    r.filepath=str(out/'now.png')
    b.ops.render.render(write_still=True)
    (out/'now.png').replace(path)
    print('FRAME',i,flush=True)
