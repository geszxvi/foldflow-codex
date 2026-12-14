"""Fold Flow 2. Blender 5.3 preview for Silk or Ribbons. See README.md."""
import os
import math
from pathlib import Path
import bpy
import numpy as np
from mathutils import Vector

design = os.environ.get('FLOW_DESIGN','Silk')
if design not in ('Silk','Ribbons'):
    raise ValueError(design)
silk = design == 'Silk'
OUT = Path(os.environ.get('FLOW_DIR', design)).resolve()
OUT.mkdir(parents=True,exist_ok=True)
scene = bpy.context.scene
bpy.ops.object.select_all(action='SELECT')
bpy.ops.object.delete(use_global=False)
TAU = 2*math.pi

def polished(name,roughness,color,anisotropy=0):
    mat=bpy.data.materials.new(name)
    mat.use_nodes=True
    tree=mat.node_tree
    tree.nodes.remove(tree.nodes.get('Principled BSDF'))
    bs=tree.nodes.new('ShaderNodeBsdfAnisotropic')
    bs.distribution='BECKMANN'
    bs.inputs['Color'].default_value=(*color,1)
    bs.inputs['Roughness'].default_value=roughness
    bs.inputs['Anisotropy'].default_value=anisotropy
    tree.links.new(bs.outputs[0],tree.nodes.get('Material Output').inputs[0])
    return mat

def patch(name,verts,material):
    ny,nx=verts.shape[:2]
    base=np.arange(nx*ny).reshape(ny,nx)[:-1,:-1].ravel()
    faces=base[:,None]+[0,1,nx+1,nx]
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata(verts.reshape(-1,3).tolist(),[],faces.tolist())
    mesh.materials.append(material)
    mesh.polygons.foreach_set('use_smooth',np.ones(len(mesh.polygons),bool))
    mesh.update()
    obj=bpy.data.objects.new(name,mesh)
    scene.collection.objects.link(obj)
    return obj

def swell(obj,verts,displacement,name,curve):
    key=obj.shape_key_add(name=name)
    key.data.foreach_set('co',(verts+displacement).astype('f').ravel())
    key.slider_min=-2
    key.slider_max=2
    for frame in range(-8,181,9):
        key.value=curve((frame-1)/162)
        key.keyframe_insert('value',frame=frame)

def cloth():
    # A bias-cut panel. Travelling waves have different speeds along warp and weft.
    x,y=np.meshgrid(np.linspace(-4.4,4.4,461),np.linspace(-4.5,4.5,481))
    s=.825*x+.565*y
    t=.825*y-.565*x
    u=s+.112*np.sin(2.85*t+.85*s)+.113*np.sin(1.46*t-1.6*s+.12)+.021*np.cos(4*s+1.1*t)
    v=t+.25*np.sin(2*s+1.3*t)
    z=.078*np.sin(1.61*s-.52*v)+.032*np.cos(2.34*t+1.1*x)
    verts=np.stack((x,y,z),axis=-1)
    mat=polished('Satin • bias weave',.135,(.93,.95,1),.25)
    obj=patch('01 • Iridescent drape',verts,mat)
    obj.shape_key_add(name='Rest')
    for idx,(phase,height,speed) in enumerate([
        (3.94*u+.14*np.sin(2.4*v),.118*(1+.14*np.sin(1.3*t+2.6*s)),4.25),
        (6.75*u+.69*np.cos(1.35*v+1.2*s),.015,5.63),
        (2.43*v-.81*u,.028,-2.14),
        (2.53*s+1.39*np.cos(t*1.67-.81*s),.029,1.9)]):
        for j in (0,1):
            delta=np.zeros_like(verts)
            delta[:,:,2]=height*np.cos(phase-j*math.pi/2)
            swell(obj,verts,delta,'Wave %d.%d'%(idx+1,j+1),
                lambda a: math.cos((a-.46)*speed-j*math.pi/2))

def silk_lights(p):
    p((.34,-.25,1),-44,.6,1.2,(.056,.048,.061))
    p((-.63,.45,.77),-30,.75,1.3,(.067,.056,.073))
    p((.12,.09,1),-37,.056,1.7,(.108,.104,.11))
    p((-.42,-.33,1),-39,.133,1.47,(.008,.022,.78))
    p((-.52,-.41,1),-39,.065,.69,(.018,.133,1.28))
    p((-.77,-.23,.89),-34,.073,.68,(.06,1.09,2.38))
    p((-.8,-.25,.86),-34,.039,.41,(.41,1.46,2.02))
    p((-.93,-.62,.21),-39,.21,1.34,(.25,.25,.25))
    p((-.63,.31,.73),-34,.18,.84,(1.24,.19,.09))
    p((-.63,.34,.7),-34,.059,.76,(3.7,3.09,3.24))
    p((-.41,.63,.79),-30,.14,.67,(1.1,.24,.14))
    p((-.39,.69,.78),-30,.036,.68,(3.8,3.54,3.38))
    p((.48,.36,1),-37,.104,.65,(.008,.02,.72))
    p((.49,.37,1),-37,.034,.51,(.011,.133,1.39))
    p((.29,.53,1),-37,.049,.37,(.017,.76,1.74))
    p((.84,.58,.32),-19,.22,.85,(.19,.163,.18))
    p((.73,.78,.26),-21,.121,.71,(1.09,.24,.12))
    p((.79,.83,.21),-21,.057,.65,(3.68,3.12,2.97))
    p((.74,-.31,.73),-28,.36,.83,(.46,.16,.96))
    p((.76,-.28,.61),-28,.14,.62,(.8,.41,1.42))
    p((.75,-.31,.67),-28,.063,.52,(2.43,2.17,2.48))
    p((-.17,-.94,.37),-49,.32,.72,(.09,.08,.51))
    p((-.52,-.85,.06),-53,.21,.86,(.041,.39,1.42))
    p((.12,.93,.12),17,.52,.33,(.047,.042,.28))

# Rails in artboard coordinates. Each row describes the visible lip (x,y,z)
# and the displacement to the opposite edge. The fan opens towards camera +Z.
rails=[
[(70,212,-60, 26,32),(36,176,-41, 28,46),(17,126,-16, 20,62),
 (32,116,-7, 20,65),(87,130,21, -4,64),(130,161,31,-22,58),
 (134,182,32,-32,58),(112,199,-4,-26,51),(76,217,-18,6,39),(75,226,-45,10,42)],
[(89,203,-115,20,43),(57,139,-92,27,64),(49,94,-63,29,79),
 (70,75,-48,25,87),(136,90,-17,9,83),(184,125,13,-21,77),
 (191,150,32,-35,81),(165,169,57,-12,83),(89,196,81,35,79),
 (23,242,104,52,84),(-14,342,132,92,55),(-30,555,155,116,8)],
[(120,153,-153,32,28),(91,119,-119,45,51),(117,82,-93,40,66),
 (169,77,-79,38,72),(230,100,-45,6,74),(266,137,-13,-24,75),
 (255,157,12,-32,86),(205,182,32,14,86),(170,223,60,55,82),
 (161,311,96,63,59),(195,585,133,109,14)],
[(183,144,-191,42,45),(148,97,-148,53,75),(139,52,-124,43,82),
 (168,28,-108,52,86),(241,38,-82,26,96),(309,74,-46,-6,82),
 (333,104,-13,-35,82),(325,118,4,-43,81),(293,130,22,-39,78),
 (277,157,45,-62,87),(288,211,74,-86,62),(346,291,108,-124,79),
 (438,368,143,-124,164),(675,482,173,-156,235)],
[(238,91,-248,43,59),(189,41,-202,46,74),(183,2,-174,47,83),
 (216,-25,-153,48,98),(290,-19,-127,21,101),(373,20,-82,-14,91),
 (409,52,-51,-46,85),(396,76,-26,-55,97),(401,107,6,-74,103),
 (481,182,53,-112,191),(612,275,89,-174,257),(831,441,140,-194,294)],
[(327,50,-297,39,73),(278,-11,-276,57,88),(280,-59,-232,44,106),
 (341,-96,-203,26,115),(468,-69,-178,15,113),(615,6,-129,-27,126),
 (718,113,-79,-39,141),(821,312,0,-103,188)]
]

def curve(rows):
    a=np.array(rows,float)
    a=np.vstack((2*a[0]-a[1],a,2*a[-1]-a[-2]))
    p,q,r,s=[a[j:j+len(rows)-1,None,:] for j in range(4)]
    t=np.arange(36)[None,:,None]/36
    c=np.vstack(((q+.5*t*((r-p)+t*((2*p-5*q+4*r-s)+t*(3*(q-r)+s-p)))).reshape(-1,5),rows[-1]))
    # Smooth the curvature of the rail so strip highlights do not kink.
    kernel=np.exp(-(np.arange(-27,28)/14)**2)
    pad=np.pad(c,((27,27),(0,0)),mode='reflect',reflect_type='odd')
    return np.column_stack([np.convolve(column,kernel/kernel.sum(),'valid') for column in pad.T])

def ribbons():
    film=polished('Dichroic • vacuum chrome',.115,(.935,.92,.94),.29)
    rim=polished('Polished edge',.069,(.97,.98,1))
    # Cooler, shaded folds on the left side of the installation.
    shade=polished('Dichroic • shaded steel',.129,(.25,.32,.49),.29)
    for j,path in enumerate(rails):
        x,y,z,dx,dy=curve(path).T
        u,v=np.meshgrid(np.linspace(0,1,len(x)),np.linspace(0,1,29))
        X=(x-274+v*dx)*.01
        Y=(148-y-v*dy)*.01
        Z=(z-52*v)*.01 + (.015+.018*np.sin(7*u+j))*np.sin(math.pi*v)
        verts=np.stack((X,Y,Z),axis=-1)
        obj=patch('%02d • Fold'%(j+1),verts,shade if j<2 else film)
        obj.visible_glossy=False
        obj.data.materials.append(rim)
        obj.shape_key_add(name='Rest')
        bias=(j-2.5)/2.5
        opening=np.stack((.255*X+.05*bias,.073*Y+.19*bias,.14*bias+.124*Y),axis=-1)
        swell(obj,verts,opening,'Fan',lambda a: -.45+.95*(1-math.cos(a*math.pi))/2)
        for k in (0,1):
            arg=2.1*X+.83*Y-.64*j-k*math.pi/2
            bend=np.stack((.028*np.cos(arg)+.043*np.sin(Y*1.72+k*1.57),
                           .054*np.sin(arg),.031*np.cos(arg+.6)+.038*v*np.sin(arg)),axis=-1)
            swell(obj,verts,bend,'Curl %d'%k,lambda a: math.cos(3.21*a-k*math.pi/2))
        solid=obj.modifiers.new('Metal core','SOLIDIFY')
        solid.thickness=.024
        solid.offset=0
        solid.material_offset_rim=1
        bevel=obj.modifiers.new('Rolled rim','BEVEL')
        bevel.width=.009
        bevel.segments=4
        bevel.limit_method='ANGLE'
        bevel.angle_limit=1.18
        bevel.use_clamp_overlap=j==0
        bevel.material=1
        bevel.harden_normals=True

def ribbon_lights(p):
    # Long, spectrally split strips against an unlit black stage.
    def prism(direction,angle,width,length,power):
        n=Vector(direction).normalized()
        r=Vector((0,1,0)).cross(n).normalized()
        a=math.radians(angle)
        d=math.cos(a)*r+math.sin(a)*n.cross(r)
        for start,radius,color in [
            (-1.63,.37,(.028,.036,.45)),(-1.11,.38,(.034,.49,1.23)),
            (-.63,.42,(.64,.72,1)),(0,.64,(2.21,1.97,1.83)),
            (.6,.39,(1.42,.78,.15)),(1,.46,(.87,.072,.089)),
            (1.43,.44,(.34,.041,.44)),(1.95,.36,(.075,.034,.34))]:
            p(n+start*width*d,angle,width*radius,length,tuple(power*c for c in color))
    prism((-.71,.21,.65),-32,.11,.68,.78)
    prism((.68,.22,.73),38,.13,.69,.65)
    prism((-.52,-.72,.31),30,.11,.75,.93)
    prism((.24,.84,-.61),-18,.134,1.18,.88)
    prism((.15,-.43,-.87),38,.158,.98,.59)
    prism((.13,.89,.34),-38,.17,.89,1.42)
    p((.09,.92,.41),-38,.26,.89,(.37,.19,.075))
    p((.49,-.67,.43),-16,.12,.43,(.08,.27,.54))
    p((-.65,.58,.56),44,.18,.56,(.04,.09,.19))
    p((.25,-.9,.18),18,.053,.97,(.31,.64,1.04))
    # Amber and magenta cards across the inner arcs.
    p((-.70,-.60,-.33),-20,.162,.31,(1.93,1.67,1.52))
    p((-.68,-.65,-.26),-20,.081,.33,(1.21,1.14,1.23))
    p((-.74,-.45,-.47),-12,.113,.26,(1.53,.61,.006))
    p((-.74,-.39,-.52),-16,.065,.21,(1.12,.037,.006))
    p((-.74,-.34,-.57),-16,.047,.18,(.57,.013,.27))
    p((-.73,-.31,-.60),-16,.059,.24,(.16,.007,.32))
    p((-.88,-.25,-.34),-29,.11,.44,(.019,.032,.17))
    p((-.66,-.75,.05),-20,.082,.37,(.86,.79,.74))
    p((-.75,-.6,.24),-29,.093,.37,(.12,.36,.63))
    p((-.28,-.73,.63),-31,.089,.35,(.14,.009,.21))
    p((-.48,-.53,.74),11,.091,.32,(.013,.072,.16))
    p((-.33,-.20,.91),33,.036,.34,(.27,.15,.14))
    p((-.24,-.18,.97),33,.024,.26,(.13,.031,.18))
    p((.78,-.13,-.61),17,.16,.32,(.018,.43,.69))
    p((.62,-.54,.56),-48,.116,.44,(.32,.014,.032))
    p((.93,-.33,-.16),16,.072,.77,(1.38,1.41,1.51))

def studio():
    # Build a float panorama from graduated lights, black flags and spectral strips.
    w,h=2048,1024
    az=(.5-(np.arange(w,dtype='f')+.5)/w)*TAU
    el=((np.arange(h,dtype='f')+.5)/h-.5)*math.pi
    x=np.outer(np.cos(el),np.cos(az))
    y=np.outer(np.cos(el),np.sin(az))
    z=np.broadcast_to(np.sin(el)[:,None],x.shape)
    light=np.zeros((h,w,4),dtype='f')
    light[:,:,:3]=[.0014,.0012,.0038]
    def panel(direction,angle,width,height,color,fall=2):
        n=Vector(direction).normalized()
        r=Vector((0,1,0)).cross(n).normalized()
        up=n.cross(r)
        a=math.radians(angle)
        left=math.cos(a)*r+math.sin(a)*up
        top=-math.sin(a)*r+math.cos(a)*up
        def dot(v): return x*v.x+y*v.y+z*v.z
        depth=dot(n)
        d=1/np.maximum(depth,.001)
        u,v=dot(left)*d,dot(top)*d
        alpha=np.exp(-(np.minimum(abs(u)/width,4)**fall+np.minimum(abs(v)/height,4)**fall))
        alpha[depth<=0]=0
        for i,k in enumerate(color):
            if k: light[:,:,i]+=alpha*k
    if silk:
        silk_lights(panel)
        light[:,:,:3]*=.135
        # Gelled softboxes at either end of the bias direction.
        a=.825*x+.565*y
        b=.825*y-.565*x
        def strip(u,w,v,h,rgb):
            lum=np.exp(-((a-u)/w)**2-((b-v)/h)**2)*np.clip(2*z+.8,0,1)
            for i,c in enumerate(rgb):
                light[:,:,i]+=c*lum
        light[:,:,:3]+=[.019,.014,.025]
        strip(.04,.31,.05,.97,(.034,.028,.023))
        strip(-.25,.04,0,1.1,(.105,.105,.112))
        strip(-.57,.22,-.03,.62,(.011,.026,.64))
        strip(-.71,.095,.01,.46,(.018,.12,1.12))
        strip(-.755,.047,.16,.28,(.008,.94,1.84))
        strip(-.77,.035,.23,.23,(.46,.86,1.2))
        strip(-.62,.143,-.49,.27,(.24,.065,.37))
        strip(-.71,.059,-.54,.23,(1.71,1.2,1.9))
        strip(.72,.15,.44,.28,(.79,.17,.061))
        strip(.74,.043,.43,.207,(2.86,2.35,2.06))
        strip(.54,.075,.29,.26,(.46,.16,.12))
        strip(.56,.031,.41,.235,(2.35,1.94,1.86))
        strip(.69,.15,-.04,.23,(.014,.032,1.13))
        strip(.71,.056,.046,.16,(.01,.32,1.57))
        strip(.56,.053,-.32,.42,(.14,.11,.15))
        strip(.82,.156,-.43,.3,(.26,.078,.66))
        strip(.84,.056,-.44,.22,(1.94,1.24,2.22))
        light[:,:,:3]*=.88
    else:
        ribbon_lights(panel)
        light[:,:,:3]*=.87
    light[:,:,3]=1
    img=bpy.data.images.new("Spectral stage • linear",width=w,height=h,float_buffer=True)
    img.colorspace_settings.name='Non-Color'
    img.pixels.foreach_set(light.ravel())
    img.file_format='OPEN_EXR'
    img.pack()
    bpy.ops.mesh.primitive_uv_sphere_add(segments=144,ring_count=72,radius=6.7,location=(0,0,0))
    dome=bpy.context.object
    dome.name='Studio • surrounding reflectors'
    dome.scale=(1.65,1.65,2.1) if silk else (.92,.92,.79)
    dome.display_type='WIRE'
    dome.visible_camera=False
    dome.visible_shadow=False
    panelmat=bpy.data.materials.new('Studio • HDR panels')
    panelmat.use_nodes=True
    panelmat.cycles.emission_sampling='NONE'
    tree=panelmat.node_tree
    tree.nodes.remove(tree.nodes.get('Principled BSDF'))
    dome.data.materials.append(panelmat)
    tc=tree.nodes.new('ShaderNodeTexCoord')
    tc.location=(-750,100)
    tex=tree.nodes.new('ShaderNodeTexEnvironment')
    tex.image=img
    tex.location=(-480,100)
    lamp=tree.nodes.new('ShaderNodeEmission')
    lamp.location=(-120,100)
    tree.links.new(tc.outputs['Object'],tex.inputs['Vector'])
    tree.links.new(tex.outputs['Color'],lamp.inputs['Color'])
    tree.links.new(lamp.outputs[0],tree.nodes.get('Material Output').inputs[0])
    world=bpy.data.worlds.new("Reflection stage")
    world.use_nodes=True
    scene.world=world
    world.cycles.sampling_method='NONE'
    world.node_tree.nodes.get('Background').inputs['Strength'].default_value=0

def setup():
    bpy.ops.object.camera_add(location=(0,0,10))
    camera=bpy.context.object
    camera.name='Unfold • open gate'
    camera.data.type='ORTHO'
    camera.data.sensor_fit='HORIZONTAL'
    scene.camera=camera
    for frame,t in [(1,0),(37,.18),(73,.41),(121,.85),(163,1)]:
        camera.data.ortho_scale=(6.12-.72*t) if silk else (5.14+.79*t)
        camera.data.keyframe_insert('ortho_scale',frame=frame)
        if silk:
            camera.location=(-.27+.54*t,.21-.42*t,10)
            camera.rotation_euler=(0,0,-.078+.18*t)
        else:
            camera.location=(-.22+.24*t,-.19+.23*t,12)
            camera.rotation_euler=(0,0,.065-.12*t)
        camera.keyframe_insert('location',frame=frame)
        camera.keyframe_insert('rotation_euler',frame=frame)
    scene.frame_start=1
    scene.frame_end=163
    for name,num in [('Cover',1),('Open • common frame',73),('Inner hold',163)]:
        scene.timeline_markers.new(name,frame=num)
    scene.render.engine='CYCLES'
    prefs=bpy.context.preferences.addons['cycles'].preferences
    try:
        prefs.compute_device_type='OPTIX'
        prefs.refresh_devices()
        for d in prefs.devices: d.use=d.type=='OPTIX'
        if any(d.use for d in prefs.devices): scene.cycles.device='GPU'
    except TypeError: pass
    scene.render.fps=30
    scene.render.resolution_x=564
    scene.render.resolution_y=630
    scene.render.resolution_percentage=100
    scene.render.use_persistent_data=silk  # Avoid stale shaded folds across successive frames.
    scene.render.image_settings.file_format='PNG'
    scene.render.image_settings.color_mode='RGB'
    scene.view_settings.view_transform='Khronos PBR Neutral'
    scene.view_settings.look='None'
    scene.cycles.blur_glossy=.1
    scene.cycles.filter_width=3.7 if silk else 1.5
    scene.cycles.samples=int(os.environ.get('FLOW_SAMPLES','96' if silk else '64'))
    scene.cycles.max_bounces=6
    scene.cycles.glossy_bounces=5
    scene.cycles.use_denoising=False
    scene.cycles.use_adaptive_sampling=False
    scene.render.film_transparent=False
    scene.frame_set(73)
    bpy.data.texts.new('Display crops').write('30 fps preview. Cover = frames 1–73, centre 270 x 630. Inner = 73–163, centre 564 x 626. Camera gate 564 x 630. Frame 73 is shared. In final video use twice as many intervals at 60 fps.')
    bpy.data.texts.new('atelier.py').write(Path(__file__).read_text(encoding='utf-8'))
    for area in bpy.context.screen.areas:
        if area.type=='VIEW_3D':
            area.spaces.active.region_3d.view_perspective='CAMERA'
            area.spaces.active.overlay.show_overlays=False
            area.spaces.active.shading.type='SOLID'
            area.spaces.active.shading.light='MATCAP'
    bpy.context.preferences.filepaths.save_version=0
    if os.environ.get('FLOW_TEST'): return
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT/(design+'.blend')),compress=True)

def preview():
    targets=os.environ.get('FLOW_FRAMES','73')
    if '-' in targets:
        start,end=map(int,targets.split('-'))
        frames=range(start,end+1)
    else:
        frames=list(map(int,targets.split(',')))
    scale=int(os.environ.get('FLOW_SCALE','1'))
    scene.render.resolution_x=564*scale
    scene.render.resolution_y=630*scale
    for i in frames:
        scene.frame_set(i)
        scene.render.filepath=str(OUT/f'gate_{i:03}.png')
        bpy.ops.render.render(write_still=True)
        print('Rendered',i,flush=True)

if __name__=='__main__':
    studio()
    if silk: cloth()
    else: ribbons()
    setup()
    preview()
