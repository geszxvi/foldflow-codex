"""Fold Flow 2: retime and sculpt three full-resolution sequences using bpy 5.3."""
from pathlib import Path
import math, os, sys, time
import bpy
import numpy as np
from mathutils import Vector
from math import sin, cos, pi

design=sys.argv[1]
src=Path(sys.argv[2]).resolve()
out=Path(sys.argv[3]).resolve()
out.mkdir(parents=True,exist_ok=True)
bpy.ops.wm.open_mainfile(filepath=str(src),load_ui=False)
scene=bpy.context.scene
camera=scene.camera
def gpu():
    bpy.context.preferences.system.use_gpu_subdivision=False
    p=bpy.context.preferences.addons['cycles'].preferences
    p.compute_device_type='OPTIX'
    p.refresh_devices()
    for d in p.devices: d.use=d.type=='OPTIX'
    devices=[d.name for d in p.devices if d.use]
    if not devices: raise RuntimeError('No OptiX GPU')
    print('OptiX',devices,flush=True)
    scene.cycles.device='GPU'

def ease(t):
    t=min(1.,max(0.,t))
    return t*t*(3-2*t)
def arrival(t):
    t=min(1,max(0,t))
    return 1-(1-t)**3*(1+3*t)
def key(o,name,f,value):
    setattr(o,name,value)
    o.keyframe_insert(name,frame=f)
def xyz(k):
    x=np.empty(len(k.data)*3,'f')
    k.data.foreach_get('co',x)
    return x.reshape(-1,3)
def morph(o,name,x):
    k=o.shape_key_add(name=name,from_mix=False)
    k.data.foreach_set('co',np.ascontiguousarray(x,dtype='f').ravel())
    return k
def retime():
    frames=list(range(1,326,3))
    actors=[o for o in scene.objects if o.type=='MESH' and not o.name.startswith('Studio')]
    actors.sort(key=lambda o:o.name)
    # Bake the original studio motion onto two separate eased time intervals.
    data={}
    for f in frames:
        c=arrival((f-1)/129)
        t=max(0,(f-145)/180)
        a=arrival(t/.93)
        u=.30*c+.70*(.48*a+.52*ease(t/.94))
        old=1+u*162
        scene.frame_set(int(old),subframe=old%1)
        data[f]=(c,t,a,u,[(o.location.copy(),o.rotation_euler.copy(),o.scale.copy(),
               [b.value for b in o.data.shape_keys.key_blocks[1:]] if o.data.shape_keys else []) for o in actors])
    for o in actors:
        o.animation_data_clear()
        if o.data.shape_keys: o.data.shape_keys.animation_data_clear()
    camera.animation_data_clear()
    camera.data.animation_data_clear()
    extra=prepare(actors)
    for f,(c,t,a,u,poses) in data.items():
        w={'Mercury':6.2-.43*c-.35*a,'Silk':6.3-.35*c-.45*a,'Ribbons':6.54-.37*c-.29*a}[design]
        key(camera.data,'ortho_scale',f,w)
        key(camera,'rotation_euler',f,(0,0,{'Mercury':.033,'Silk':.094,'Ribbons':-.055}[design]*ease(t/.92)))
        key(camera,'location',f,(.02*a,0,12))
        for j,(o,(loc,rot,sc,ks)) in enumerate(zip(actors,poses)):
            for idx,val in enumerate(ks):
                key(o.data.shape_keys.key_blocks[idx+1],'value',f,val)
            if design=='Mercury':
                if j==0:
                    # Stored curvature relaxes during the transition from bead to splash.
                    rot.z+=1.36-.61*c-.75*a
                    sc.x*=.30+.32*c+.38*a
                    sc.y*=.37+.27*c+.36*a
                    sc.z*=.48+.25*c+.27*a
                    loc.x=loc.x*a
                    loc.y=loc.y*a-.20*(1-c)
                    key(extra[0],'value',f,1-.28*c-.72*a)
                else:
                    # Stagger the detached droplets. Large lobes emerge behind the centre.
                    q=arrival((t-.013*(j%5))/.85)
                    if j<=4:
                        r=.012+.988*q
                        loc.x*=q
                        loc.y*=q
                        loc.z=-1.52+(loc.z+1.52)*q
                        sc*=r
                        rot.z+=(1-q)*(.46 if j%2 else -.42)
                    else:
                        b=(j in (5,6,7,10,11,14))
                        frac=(.42 if b else .10)*ease((c-.14)/.86)
                        radius=frac+(1-frac)*q
                        angle=(1-q)*(.18*sin(j*4)+.09)
                        x,y=loc.x,loc.y
                        loc.x=(x*cos(angle)-y*sin(angle))*radius
                        loc.y=(x*sin(angle)+y*cos(angle))*radius
                        loc.z=loc.z*q-.65*(1-q)
                        sc*=.008+.992*((.52 if b else 0)*c*(1-q)+q)
                key(o,'location',f,loc)
                key(o,'rotation_euler',f,rot)
                key(o,'scale',f,sc)
            else:
                animate_surface(o,j,f,c,t,a,u,extra)
    scene.frame_start=1
    scene.frame_end=325
    scene.render.fps=60
    scene.timeline_markers.clear()
    for f,n in [(1,'Closed'),(145,'Common pose'),(325,'Open')]:
        scene.timeline_markers.new(n,frame=f)
    scene.frame_set(145)
    scene.render.resolution_x=2256
    scene.render.resolution_y=2520
    scene.render.resolution_percentage=100
    scene.render.image_settings.file_format='PNG'
    scene.render.image_settings.compression=4
    scene.render.image_settings.color_mode='RGB'
    scene.render.image_settings.color_depth='8'
    scene.render.use_file_extension=True
    scene.render.use_persistent_data=design!='Ribbons'
    scene.cycles.samples={'Mercury':40,'Silk':36,'Ribbons':24}[design]
    scene.cycles.filter_width={'Mercury':1.68,'Silk':3.0,'Ribbons':1.55}[design]
    scene.cycles.use_adaptive_sampling=True
    scene.cycles.adaptive_min_samples=6
    scene.cycles.adaptive_threshold=.018 if design=='Mercury' else .027
    if design=='Mercury': scene.cycles.adaptive_min_samples=12
    scene.render.filepath='//frames/f_'
    bpy.context.preferences.filepaths.save_version=0
    for b in list(bpy.data.texts):
        if b.name=='Display crops': bpy.data.texts.remove(b)
    bpy.data.texts.new('Display crops').write('60 fps. 1–145 cover centre 1080 x 2520; 145–325 inner centre 2256 x 2504. Hold frame 145 between clips.')
    bpy.data.texts.new('finish.py').write(Path(__file__).read_text(encoding='utf-8'))
    bpy.ops.wm.save_as_mainfile(filepath=str(out/(design+'.blend')),compress=True)

def prepare(actors):
    if design=='Mercury':
        # A single controlled reflection from the softbox dome. No secondary
        # images of adjacent droplets or of the meniscus inside the metal.
        for body in actors:
            body.visible_glossy=False
            for m in body.modifiers:
                if m.type=='SUBSURF':
                    m.render_levels=1
            if not any(m.type=='SUBSURF' for m in body.modifiers):
                body.modifiers.new('Continuous rim','SUBSURF').render_levels=1
            for material in body.data.materials:
                for n in material.node_tree.nodes:
                    if 'Roughness' in n.inputs: n.inputs['Roughness'].default_value=.092
            if not body.data.shape_keys: continue
            # Relax every pose on the same adjacency graph, preserving the
            # displacement between poses and the overall volume of the drop.
            edges=np.empty(len(body.data.edges)*2,np.int32)
            body.data.edges.foreach_get('vertices',edges)
            edges=edges.reshape(-1,2)
            l,r=np.vstack((edges,edges[:,::-1])).T
            degree=np.bincount(l)[:,None]
            basis=xyz(body.data.shape_keys.key_blocks[0]).astype(float)
            center=basis.mean(0)
            smooth=basis.copy()
            for _ in range(48 if len(basis)>30000 else 19):
                smooth=.27*smooth+.73*np.stack([np.bincount(l,smooth[r,k]) for k in range(3)],axis=1)/degree
            delta=(smooth-center)*basis.std(0)/smooth.std(0)+center-basis
            for block in body.data.shape_keys.key_blocks:
                block.data.foreach_set('co',np.ascontiguousarray(xyz(block)+delta,dtype='f').ravel())
            body.data.vertices.foreach_set('co',np.ascontiguousarray(basis+delta,dtype='f').ravel())
            body.data.update()
        # Diffuse the surface of the same manifold to make a softened compact state.
        o=actors[0]
        verts=xyz(o.data.shape_keys.key_blocks[0]).astype(float)
        e=np.empty(len(o.data.edges)*2,np.int32)
        o.data.edges.foreach_get('vertices',e)
        edges=e.reshape(-1,2)
        i,j=np.vstack([edges,edges[:,::-1]]).T
        deg=np.bincount(i)
        for _ in range(310):
            verts=.20*verts+.80*np.column_stack([np.bincount(i,verts[j,k])/deg for k in range(3)])
        verts[:,2]*=1.48
        verts[:,1]*=1.08
        return [morph(o,'Surface tension',verts)]
    return folded_shapes(actors)

def render():
    target=sys.argv[4] if len(sys.argv)>4 else '1-325'
    start=time.monotonic()
    for token in target.split(','):
        l,*r=token.split('-')
        for f in range(int(l),int(r[0] if r else l)+1):
            path=out/f'f_{f:03}.png'
            if path.exists() and path.stat().st_size>10000: continue
            scene.frame_set(f)
            scene.render.use_border=f<145
            scene.render.use_crop_to_border=f<145
            if f<145:
                scene.render.border_min_x=588.1/2256
                scene.render.border_max_x=1668.1/2256
                scene.render.border_min_y=0
                scene.render.border_max_y=1
            scene.render.filepath=str(path)
            bpy.ops.render.render(write_still=True)
            print('Frame',f,round(time.monotonic()-start,2),flush=True)

def folded_shapes(actors):
    keys=[]
    for j,o in enumerate(actors):
        v=xyz(o.data.shape_keys.key_blocks[0])
        x,y,z=v.T
        if design=='Silk':
            # Cross the grain with a pair of softer travelling ridges. No
            # edge of the material enters either camera gate.
            phase=1.84*x-1.42*y+.66*np.sin(x+.78*y)
            d=np.zeros_like(v)
            pair=[]
            for n in range(2):
                d[:,2]=.048*np.cos(phase-n*pi/2)*(.8+.2*np.cos(1.6*y+.5*x))
                pair.append(morph(o,'Cross current '+str(n),v+d))
            keys.append(pair)
            # Directional falloff at the top of the installation keeps the
            # clock readable, including when a white specular peak passes.
            tree=o.data.materials[0].node_tree
            bs=next(n for n in tree.nodes if 'Roughness' in n.inputs)
            geom=tree.nodes.new('ShaderNodeNewGeometry')
            sep=tree.nodes.new('ShaderNodeSeparateXYZ')
            zone=tree.nodes.new('ShaderNodeMapRange')
            zone.interpolation_type='SMOOTHERSTEP'
            for i,val in enumerate([.40,2.52,1.0,.22],1): zone.inputs[i].default_value=val
            mul=tree.nodes.new('ShaderNodeVectorMath')
            mul.operation='SCALE'
            mul.inputs[0].default_value=(.94,.96,1.)
            tree.links.new(geom.outputs['Position'],sep.inputs[0])
            tree.links.new(sep.outputs['Y'],zone.inputs[0])
            tree.links.new(zone.outputs[0],mul.inputs['Scale'])
            tree.links.new(mul.outputs[0],bs.inputs['Color'])
        else:
            # The six metal strips are already curved across the cover.
            # Shape changes follow the rail instead of collapsing the X axis.
            b=(j-2.5)/2.5
            yaw=.33*np.sin(.95*y+.34*j)+.12*b
            lip=.22*np.sin(1.33*x+.57*y-.32*j)
            sweep=np.stack((yaw-.11*y,lip+.095*b,.14*np.cos(1.17*x-.64*y+.43*j)),axis=1)
            roll=np.stack((.095*np.sin(1.12*y+.42*j),.13*np.cos(1.18*x-.36*j),
                       .154*np.sin(1.05*x+.87*y-.51*j)),axis=1)
            keys.append((morph(o,'Bias-cut arc',v+sweep),morph(o,'Turn into light',v+roll)))
    return keys

def animate_surface(o,j,f,c,t,a,u,extra):
    if design=='Silk':
        # Cover: the diagonals slide past one another. Inner: a longer
        # counter-current opens the folds outwards to the original broad drape.
        h=arrival((f-1)/132)
        p=4.18*(h-1)+3.36*a
        for i,k in enumerate(o.data.shape_keys.key_blocks[1:9]):
            m=i//2
            phi=[4.25,5.63,-2.14,1.9][m]*.54+([1.,1.24,-.58,.69][m])*(p-3.36)
            key(k,'value',f,cos(phi-(i%2)*pi/2)*([.94,.77,.94,.92][m]+.06*a))
        for i,k in enumerate(extra[j]):
            key(k,'value',f,(1-.9*a)*cos(-p*.91-i*pi/2))
        key(o,'scale',f,(1.27-.18*h-.09*a,1.20-.16*h-.04*a,1.1-.1*a))
        key(o,'location',f,(.28*(1-h)-.13*(1-a),.15*(1-h),0))
        key(o,'rotation_euler',f,(0,0,-.116+.15*h-.034*a))
    else:
        b=(j-2.5)/2.5
        lag=.043*j
        h=arrival(((f-1)/135-lag)/(.98-lag))
        q=arrival((t-.028*j)/(.93-.028*j))
        fan,curl0,curl1=o.data.shape_keys.key_blocks[1:4]
        key(fan,'value',f,-.89+.78*h+.61*q)
        for i,k in enumerate([curl0,curl1]):
            key(k,'value',f,cos(3.21*q+3.45*(h-1)-i*pi/2))
        key(extra[j][0],'value',f,(1-.66*h)*(1-q))
        key(extra[j][1],'value',f,.82*sin(pi*h)+.55*sin(pi*q))
        key(o,'location',f,(-.13-.20*(1-h)+.13*q,
            -.63*(1-h)-.33*(1-q)+.115*b*(1-q),.05*b*(1-q)))
        key(o,'scale',f,(.76-.053*h+.293*q,.78+.07*h+.15*q,.82+.18*q))
        key(o,'rotation_euler',f,(0,0,(.19-.11*b)*(1-h)-.136*(1-q)+.075*b*sin(pi*q)))
gpu()
if src.parent!=out: retime()
render()
