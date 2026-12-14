"""Fold Flow 2 / Mercury. Run in Blender 5.3 with --background --factory-startup --python chrome.py.
All geometry, animation and the radiance map are generated locally. No external textures.
Set MERCURY_DIR to the output directory. Set MERCURY_FRAMES to '1,73,163' or '1-163'.
The camera renders a full gate. See the saved scene's text block for the display crops.
"""
import os
import math
from pathlib import Path
import bpy
import numpy as np
from mathutils import Vector

OUT = Path(os.environ.get("MERCURY_DIR", "mercury")).resolve()
OUT.mkdir(parents=True, exist_ok=True)
scene = bpy.context.scene
bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete(use_global=False)
TAU = 2 * math.pi
# Control points in artboard coordinates. The lip on the left folds over a deep bay.
hero = [(101,121),(108,108),(125,102),(148,105),(170,115),(192,133),
        (211,145),(229,148),(242,143),(246,133),(240,122),(224,113),
        (196,103),(183,93),(182,81),(191,68),(207,59),(223,59),
        (242,65),(255,63),(275,52),(294,49),(312,55),(328,70),
        (343,99),(354,117),(375,132),(404,146),(421,160),(430,177),
        (430,195),(421,213),(404,226),(385,231),(362,228),(338,218),
        (315,211),(295,212),(285,220),(278,240),(264,250),(248,250),
        (232,243),(214,227),(198,218),(169,211),(151,202),(144,189),
        (147,169),(142,156),(125,148),(109,139)]
upper = [(293,-16),(331,-46),(360,-69),(377,-100),(397,-127),(457,-166),
         (498,-196),(568,-190),(629,-65),(608,42),(572,65),(541,76),
         (518,98),(496,103),(478,95),(462,73),(439,54),(411,47),
         (365,55),(339,51),(317,39),(298,18)]
west = [(-108,131),(-56,137),(-10,160),(22,190),(49,214),(66,216),
        (91,207),(111,209),(133,219),(148,236),(155,254),(164,271),
        (182,281),(209,285),(242,286),(270,290),(299,303),(326,327),
        (330,358),(315,390),(277,418),(242,426),(206,423),(178,416),
        (138,446),(92,479),(38,508),(-83,520)]
east = [(456,159),(468,144),(476,126),(479,103),(492,107),(512,108),
        (535,88),(576,72),(641,98),(632,220),(581,232),(551,239),(522,238),
        (490,225),(463,204),(454,186),(458,169)]
foot = [(340,342),(357,319),(380,301),(387,280),(391,257),(402,245),
        (419,241),(443,249),(469,244),(489,251),(498,267),(496,291),
        (503,316),(531,330),(565,339),(601,377),(546,514),(373,485),(360,427)]
small = [(21,42),(30,28),(53,15),(72,13),(94,19),(112,32),(122,39),
         (142,45),(148,55),(142,65),(119,79),(98,80),(73,69),(44,61),(27,55)]
# A connected pearl pair just beyond the ridge.
pearls = [(385,115),(387,105),(396,100),(401,96),(399,84),(403,75),
          (413,69),(423,72),(426,83),(421,94),(410,99),(407,112),(400,124),(390,124)]

def outline(points):
    p = np.array(points, dtype=float)
    a,b,c,d = np.roll(p,1,0),p,np.roll(p,-1,0),np.roll(p,-2,0)
    t = np.arange(32)[None,:,None] / 32
    return (b[:,None] + .5*t*((c-a)[:,None]+t*((2*a-5*b+4*c-d)[:,None]
             +t*((3*(b-c)+d-a)[:,None])))).reshape(-1,2)

def inside_grid(path, x, y):
    p, q = path, np.roll(path,-1,axis=0)
    mask = np.zeros((len(y),len(x)),bool)
    for row,level in enumerate(y):
        hits=(p[:,1]>level)!=(q[:,1]>level)
        a,b=p[hits],q[hits]
        cross=a[:,0]+(level-a[:,1])*(b[:,0]-a[:,0])/(b[:,1]-a[:,1])
        mask[row]=np.searchsorted(np.sort(cross),x)%2==1
    return mask

def membrane(path, spacing):
    # Solve -Laplacian(h²)=constant with zero height at the contour. This gives
    # a rounded rim and a smooth connected volume even at reentrant corners.
    low=path.min(0)-spacing*6
    extent=np.ceil((path.max(0)-low)/spacing).astype(int)+6
    f=None
    for div in [8,4,2,1]:
        step=spacing*div
        x,y=[low[i]+np.arange(0,extent[i],div)*spacing for i in [0,1]]
        mask=inside_grid(path,x,y)
        if f is None:
            f=np.zeros(mask.shape)
        else:
            f=f.repeat(2,0).repeat(2,1)[:len(y),:len(x)]
        for _ in range(160 if div>=4 else 90):
            f=(.25*(np.roll(f,1,0)+np.roll(f,-1,0)+np.roll(f,1,1)+np.roll(f,-1,1))+step*step)*mask
    # Continue the field through the rim before extracting the zero surface.
    neg=~mask
    for _ in range(4):
        neighbours=[np.roll(f,k,j) for k in (-1,1) for j in (0,1)]
        f=np.where(neg,-np.maximum(step**2,np.max(neighbours,axis=0)),f)
    for _ in range(3):
        f=(4*f+np.roll(f,1,0)+np.roll(f,-1,0)+np.roll(f,1,1)+np.roll(f,-1,1))*.125
    return np.meshgrid(x,y),f

def surface_net(x,y,f,mid,step):
    # One vertex per crossing cell, connected around each intersected grid edge.
    z=np.arange(math.floor((mid-np.sqrt(f.clip(0))).min()/step)-2,
                math.ceil((mid+np.sqrt(f.clip(0))).max()/step)+3)*step
    field=f[:,:,None].astype('f')-(z[None,None,:].astype('f')-mid[:,:,None].astype('f'))**2
    pos=field>0
    size=np.array(field.shape)-1
    index=np.full(size,-1,dtype=np.int32)
    edges=[]
    for axis in range(3):
        sl=[slice(None)]*3
        sl[axis]=slice(None,-1)
        p=np.array(np.where(pos[tuple(sl)]!=np.roll(pos,-1,axis)[tuple(sl)])).T
        a,b=(axis+1)%3,(axis+2)%3
        ring=np.array([[0,0],[-1,0],[-1,-1],[0,-1]])
        cells=np.repeat(p[:,None,:],4,axis=1)
        cells[:,:,a]+=ring[:,0]
        cells[:,:,b]+=ring[:,1]
        index[tuple(cells.reshape(-1,3).T)]=0
        v=field[tuple(p.T)]
        hit=p.astype(float)
        other=p.copy()
        other[:,axis]+=1
        hit[:,axis]+=v/(v-field[tuple(other.T)])
        edges.append((cells,hit,v>0))
    n=np.count_nonzero(index==0)
    index[index==0]=np.arange(n)
    sums=np.zeros((n,3))
    count=np.zeros(n)
    faces=[]
    for cells,hit,orient in edges:
        ids=index[tuple(cells.reshape(-1,3).T)].reshape(-1,4)
        ids[~orient]=ids[~orient,::-1]
        faces.append(ids)
        np.add.at(sums,ids.ravel(),hit.repeat(4,0))
        np.add.at(count,ids.ravel(),1)
    quads=np.concatenate(faces)
    xyz=(sums/count[:,None])[:,[1,0,2]]*step+[x.min(),y.min(),z.min()]
    xyz[:,1]=308-xyz[:,1]
    # Tangential averaging suppresses grid imprint without changing the topology.
    sources=quads.ravel()
    target=np.roll(quads,-1,axis=1).ravel()
    degree=np.bincount(sources,minlength=n)
    for _ in range(33):
        avg=np.column_stack([np.bincount(sources,xyz[target,i],minlength=n) for i in range(3)])
        xyz=.25*xyz+.75*avg/degree[:,None]
    return xyz,quads

def metal():
    mat=bpy.data.materials.new('Mercury • polished alloy')
    mat.use_nodes=True
    tree=mat.node_tree
    bs=tree.nodes.new('ShaderNodeBsdfAnisotropic')
    bs.inputs['Color'].default_value=(.94,.945,.98,1)
    bs.inputs['Roughness'].default_value=.025
    tree.links.new(bs.outputs[0],tree.nodes.get('Material Output').inputs[0])
    tree.nodes.remove(tree.nodes.get('Principled BSDF'))
    return mat
alloy=metal()
def sculpt(name,points,thick,depth,step,phase):
    (x,y),f=membrane(outline(points),step)
    mid=4*np.sin(.027*x+.018*y+phase)+3*np.sin(.041*y-.014*x+phase)
    if name=='01 • Tidal body':
        mid+=8*np.exp(-((x-293)/40)**2-((y-86)/58)**2)-9*np.exp(-((x-318)/60)**2-((y-162)/22)**2)
        mid+=3*np.sin(x*.038+y*.014)
    f*=thick**2*(1+.18*np.sin(.019*x-.03*y+phase))
    xyz,faces=surface_net(x,y,f,mid,step)
    centre=xyz.mean(0)
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata(((xyz-centre)*.01).tolist(),[],faces.tolist())
    mesh.update()
    obj=bpy.data.objects.new(name,mesh)
    scene.collection.objects.link(obj)
    obj.location=((centre[0]-274)*.01,(centre[1]-154)*.01,depth)
    mesh.materials.append(alloy)
    mesh.polygons.foreach_set('use_smooth',np.ones(len(mesh.polygons),bool))
    obj.shape_key_add(name='Rest')
    X,Y,Z=(xyz-centre).T
    for j in range(2):
        key=obj.shape_key_add(name=['Longitudinal swell','Returning ripple'][j])
        shift=phase+j*1.72
        delta=np.column_stack((6*np.sin(Y*.030+shift)+.068*X*np.cos(shift),
                               9*np.sin(.025*X+shift)-.077*Y*np.cos(shift),
                               4*np.sin(.025*X-.031*Y+shift)+2*np.sin(.04*Y+shift)))
        if name.startswith('01'):
            delta[:,1]+=8*np.cos(shift)*np.exp(-((X-34)/40)**2-((Y-60)/43)**2)
        key.data.foreach_set("co",((xyz-centre+delta)*.01).astype('f').ravel())
        key.slider_min=-1.1
        for frame in range(-23,198,12):
            t=(frame-1)/162
            key.value=.93*math.sin(4.5*t+shift-.9)
            key.keyframe_insert('value',frame=frame)
    sub=obj.modifiers.new("Polished surface","SUBSURF")
    sub.levels=1
    sub.render_levels=0
    print(name,len(xyz),'vertices',flush=True)
    return obj

def drift(obj,dx,dy,spin,phase):
    base=obj.location.copy()
    angle=obj.rotation_euler.copy()
    for frame in range(-23,198,12):
        t=(frame-1)/162
        u=math.sin(3.1*t+phase)
        v=math.cos(3.1*t+phase)
        obj.location=base+Vector((dx*(u-math.sin(phase+2.3)),dy*(v-math.cos(phase+2.3)),.08*u))
        obj.rotation_euler=(angle.x+.084*v,angle.y+.086*u,angle.z+spin*(u-math.sin(phase+2.3)))
        obj.keyframe_insert('location',frame=frame)
        obj.keyframe_insert('rotation_euler',frame=frame)

def pearl(name,x,y,z,sx,sy,sz,theta,phase):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=64,ring_count=40,location=((x-274)*.01,(154-y)*.01,z))
    obj=bpy.context.object
    obj.name=name
    obj.scale=(sx*.01,sy*.01,sz*.01)
    obj.rotation_euler.z=theta
    for face in obj.data.polygons: face.use_smooth=True
    obj.data.materials.append(alloy)
    drift(obj,.15,.13,.31,phase)

def geometry():
    for name,points,thickness,z,step,phase,dx,dy,spin in [
        ('01 • Tidal body',hero,.69,0,1.5,0,.045,.08,.096),
        ('02 • Suspended arc',upper,.62,-.80,2.1,1.2,.11,.14,.12),
        ('03 • Lower eddy',west,.59,-.34,2,3.8,.13,.09,.13),
        ('04 • Eastern shelf',east,.58,-1.62,1.7,1.9,.12,.08,.18),
        ('05 • South shoal',foot,.62,-.95,1.85,4.6,.09,.12,.22),
        ('06 • Silver skiff',small,.76,.19,1.05,2,.15,.11,.18),
        ('07 • Twin',pearls,.85,.18,.72,2.6,.12,.09,.21)]:
        obj=sculpt(name,points,thickness,z,step,phase)
        offsets=[(0,0),(.29,.34),(-.32,-.41),(-.04,.02),(.24,-.54),(-.19,.28),(.10,.19)]
        if name.startswith('05'): obj.scale.y=1.35
        offset=offsets[int(name[:2])-1]
        obj.location.x+=offset[0]
        if name.startswith('03'): obj.scale.y=.87
        if name.startswith('02'): obj.scale.x=1.30
        obj.location.y+=offset[1]
        obj.rotation_euler.x,obj.rotation_euler.y=[(0,.01),(-.69,.13),(.45,-.08),(-.25,.48),(.24,.45),(.28,.11),(.16,.3)][int(name[:2])-1]
        drift(obj,dx,dy,spin,phase)
    for i,params in enumerate([(229,22,.15,9,8,7,.6),(60,157,-.38,23,29,25,.32),
        (18,113,.18,9,10,9,.24),(348,267,.31,13,10,8,.35),(197,-116,.22,18,14,16,-.4),
        (170,-58,-.38,15,12,10,.5),(113,-83,.18,5,6,6,.1),(330,368,.7,7,10,9,-.6)]):
        pearl('Bead %02d'%(i+1),*params,i*1.59)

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
    panel((-.40,.31,.89),-24,.32,.61,(.32,.29,.30))
    panel((-.6,.52,.7),-32,.27,.83,(1.36,1.25,1.32))
    panel((-.72,.52,.62),-32,.076,.88,(1.12,1.05,1.1))
    panel((-.32,.38,.9),-32,.25,.78,(.66,.62,.68))
    panel((.06,.27,1),20,.32,.49,(.034,.024,.10))
    panel((-.32,-.35,.92),27,.59,.22,(.10,.012,.22))
    panel((-.44,-.45,.8),24,.56,.14,(1.05,.48,1.17))
    panel((-.82,-.26,.44),-14,.32,.13,(.63,.08,.54))
    panel((.51,-.27,.82),25,.63,.36,(.001,.046,.36))
    panel((.68,-.43,.56),12,.64,.31,(.0,.96,1.43))
    panel((.65,-.50,.54),16,.64,.19,(.018,1.58,1.67))
    panel((.27,-.82,.55),-8,.85,.062,(1.2,1.25,1.5))
    panel((.06,-.93,.36),-21,.52,.16,(.2,.09,.63))
    panel((-.76,-.58,.25),-45,.82,.16,(.02,.51,1.2))
    panel((-.76,-.61,.12),-45,.72,.034,(1.8,2.6,2.7),4)
    panel((.82,.35,.47),35,.16,.35,(.36,.017,.74))
    panel((.84,.49,.29),35,.046,.64,(1.63,.18,1.15))
    panel((.88,.46,.18),35,.025,.5,(2.8,2.7,3.1),4)
    panel((-.25,.92,.35),-15,.52,.079,(2.1,2.35,2.65),4)
    panel((.20,.95,.20),-16,.45,.12,(.08,.04,.57))
    panel((.82,-.04,.21),42,.078,.36,(.84,.12,.02))
    panel((.86,-.05,.26),42,.044,.36,(.0,.73,.11))
    panel((.91,-.06,.31),42,.053,.36,(.0,.33,1.13))
    panel((-.6,.57,.45),-32,.22,.46,(.69,.67,.68))
    for i,c in enumerate([(.53,.04,.06),(.50,.27,.05),(.15,.55,.06),(.02,.37,.60),(.22,.04,.56)]):
        panel((.59,.64-i*.04,-.3),-48,.27,.024,c)
        panel((-.71,-.19-i*.055,-.33),-23,.29,.034,c)
    for i,c in enumerate([(.5,.015,.11),(.63,.19,.04),(.24,.51,.19),(.03,.38,.53),(.02,.09,.63),(.25,.03,.37)]):
        panel((.06+i*.065,-.14+i*.015,1),24,.046,.33,tuple(.49*k for k in c))
        panel((-.45-i*.063,-.08-i*.032,.94),-28,.04,.33,tuple(.38*k for k in c))
    for j in range(5):
        a=j*TAU/5+.13
        panel((math.cos(a),math.sin(a),-.56),8,.12,.52,(.28,.29,.30))
        panel((math.cos(a),math.sin(a),-.76),-3,.054,.28,(1.43,1.51,1.77),4)
    panel((-.5,.31,-1),33,.68,.065,(3.,2.8,3.2),4)
    panel((.01,-.14,-1),-26,.82,.027,(2.6,2.65,2.92),4)
    panel((-.14,-.38,-1),-26,.74,.12,(.085,.06,.33))
    panel((.5,.4,-1),-21,.048,.53,(.23,.52,1.94))
    panel((.05,.34,-1),54,.06,.73,(1.55,1.65,1.7),6)
    light[:,:,:3]=np.maximum(light[:,:,:3]-.027,0)**1.65
    light[:,:,:3]*=[.50,.52,.52]
    light[:,:,3]=1
    img=bpy.data.images.new("Spectral stage • linear",width=w,height=h,float_buffer=True)
    img.colorspace_settings.name='Non-Color'
    img.pixels.foreach_set(light.ravel())
    img.file_format='OPEN_EXR'
    img.pack()
    bpy.ops.mesh.primitive_uv_sphere_add(segments=144,ring_count=72,radius=6.7,location=(0,0,0))
    dome=bpy.context.object
    dome.name='Studio • surrounding reflectors'
    dome.scale=(.81,.82,.59)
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
    # Reconstruct the reflection point and feather the chromatic stage into
    # a subdued silver environment at the edges of the set.
    def node(kind,pos,op=None):
        v=tree.nodes.new('ShaderNode'+kind)
        v.location=pos
        if op: v.operation=op
        return v
    link=tree.links.new
    geo=node('NewGeometry',(-1510,-150))
    ray=node('LightPath',(-1510,-585))
    dist=node('VectorMath',(-1280,-400),'SCALE')
    link(geo.outputs['Incoming'],dist.inputs[0])
    link(ray.outputs['Ray Length'],dist.inputs['Scale'])
    origin=node('VectorMath',(-1080,-200),'ADD')
    link(geo.outputs['Position'],origin.inputs[0])
    link(dist.outputs[0],origin.inputs[1])
    weight=node('VectorMath',(-890,-200),'MULTIPLY')
    link(origin.outputs[0],weight.inputs[0])
    weight.inputs[1].default_value=(.69,1,.12)
    radial=node('VectorMath',(-700,-210),'LENGTH')
    link(weight.outputs[0],radial.inputs[0])
    zone=node('MapRange',(-500,-220))
    zone.interpolation_type='SMOOTHERSTEP'
    link(radial.outputs['Value'],zone.inputs[0])
    zone.inputs[1].default_value=.92
    zone.inputs[2].default_value=2.23
    zone.inputs[4].default_value=.81
    silver=node('RGBToBW',(-260,80))
    link(tex.outputs[0],silver.inputs[0])
    tonal=node('Math',(-70,80),'POWER')
    link(silver.outputs[0],tonal.inputs[0])
    tonal.inputs[1].default_value=1.84
    mix=node('MixRGB',(140,70))
    link(zone.outputs[0],mix.inputs[0])
    link(tex.outputs[0],mix.inputs[1])
    link(tonal.outputs[0],mix.inputs[2])
    lamp.location=(380,70)
    tree.nodes.get('Material Output').location=(620,70)
    link(mix.outputs[0],lamp.inputs['Color'])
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
        camera.data.ortho_scale=7.05-1.62*t
        camera.data.keyframe_insert('ortho_scale',frame=frame)
        camera.location=(-.087+.037*t,.18-.24*t,10)
        camera.rotation_euler=(0,0,-.077+.11*t)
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
    scene.render.use_persistent_data=True
    scene.render.image_settings.file_format='PNG'
    scene.render.image_settings.color_mode='RGB'
    scene.view_settings.view_transform='Khronos PBR Neutral'
    scene.view_settings.look='None'
    scene.cycles.blur_glossy=0
    scene.cycles.samples=int(os.environ.get('MERCURY_SAMPLES','64'))
    scene.cycles.max_bounces=6
    scene.cycles.glossy_bounces=5
    scene.cycles.use_denoising=False
    scene.cycles.use_adaptive_sampling=False
    scene.render.film_transparent=False
    scene.frame_set(73)
    bpy.data.texts.new('Display crops').write('30 fps preview. Cover = frames 1–73, centre 270 x 630. Inner = 73–163, centre 564 x 626. Camera gate 564 x 630. Frame 73 is shared. In final video use twice as many intervals at 60 fps.')
    bpy.data.texts.new('chrome.py').write(Path(__file__).read_text(encoding='utf-8'))
    for area in bpy.context.screen.areas:
        if area.type=='VIEW_3D':
            area.spaces.active.region_3d.view_perspective='CAMERA'
            area.spaces.active.overlay.show_overlays=False
            area.spaces.active.shading.type='SOLID'
            area.spaces.active.shading.light='MATCAP'
    bpy.context.preferences.filepaths.save_version=0
    if os.environ.get('MERCURY_TEST'): return
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT/'Mercury.blend'),compress=True)

def preview():
    targets=os.environ.get('MERCURY_FRAMES','73')
    if '-' in targets:
        start,end=map(int,targets.split('-'))
        frames=range(start,end+1)
    else:
        frames=list(map(int,targets.split(',')))
    scale=int(os.environ.get('MERCURY_SCALE','1'))
    scene.render.resolution_x=564*scale
    scene.render.resolution_y=630*scale
    for i in frames:
        scene.frame_set(i)
        scene.render.filepath=str(OUT/f'gate_{i:03}.png')
        bpy.ops.render.render(write_still=True)
        print('Rendered',i,flush=True)

if __name__=='__main__':
    studio()
    geometry()
    setup()
    preview()
