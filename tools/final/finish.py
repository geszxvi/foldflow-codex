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
    scene.cycles.samples={'Mercury':20,'Silk':36,'Ribbons':24}[design]
    scene.cycles.filter_width={'Mercury':1.68,'Silk':3.7,'Ribbons':1.55}[design]
    scene.cycles.use_adaptive_sampling=True
    scene.cycles.adaptive_min_samples=6
    scene.cycles.adaptive_threshold=.027
    scene.render.filepath='//frames/f_'
    bpy.context.preferences.filepaths.save_version=0
    for b in list(bpy.data.texts):
        if b.name=='Display crops': bpy.data.texts.remove(b)
    bpy.data.texts.new('Display crops').write('60 fps. 1–145 cover centre 1080 x 2520; 145–325 inner centre 2256 x 2504. Hold frame 145 between clips.')
    bpy.data.texts.new('finish.py').write(Path(__file__).read_text(encoding='utf-8'))
    bpy.ops.wm.save_as_mainfile(filepath=str(out/(design+'.blend')),compress=True)

def prepare(actors):
    if design=='Mercury':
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
            # Turn a bias-cut sheet into a vertical, loosely pleated scarf.
            r=x/4.4
            height=y/4.5
            phi=2.55*height+.35
            pleat=pi*(1.9*r+.21*np.sin(2.4*height+.7))
            folded=np.stack((.69*r*(.91+.14*np.cos(2.8*height))+.245*np.sin(phi)+.036*np.sin(pleat),
                            3.92*height+.18*r*np.sin(phi+.7)+.13*np.cos(2.9*r-.9*height),
                            .077*z+.114*np.cos(pleat)+.26*r*np.sin(phi)+.072*np.sin(4*height)),axis=1)
            # Held sides travel at different speeds along the drape.
            flex=np.stack((.34*r*np.sin(2.08*y-.6)+.19*np.sin(y),
                           .13*np.sin(1.48*x-1.19*y),.114*np.sin(2.63*x+.57*y)),axis=1)
        else:
            # Bundle each strip around the same axis. Outside leaves lag the centre.
            h=np.clip((y+5.4)/8.1,0,1)
            b=(j-2.5)/2.5
            folded=np.stack(((.278*x-.064*np.maximum(x-1.6,0))*(.09+.91*np.sin(pi*h)**.74)+.119*np.sin(1.12*y+.42*j)*h+.077*b*h-.116,
                             .53*y+.59+.19*b-.095*np.cos(1.4*x+j)-1.45*np.maximum(0,-y-2.1)**1.17,
                             .39*z+.061*np.sin(1.83*y+j*.63)+.064*x),axis=1)
            flex=np.stack((.16*np.sin(1.1*y+.59*j)+.14*b,
                            .09*np.cos(1.17*x+.8*j),.095*np.sin(1.72*y+.6*j)),axis=1)
        keys.append((morph(o,'Gather',folded),morph(o,'Release',v+flex)))
    return keys

def animate_surface(o,j,f,c,t,a,u,extra):
    if design=='Silk':
        q=arrival(t/.96)
        for k in o.data.shape_keys.key_blocks[1:9]:
            k.value*=.079+.921*q
            k.keyframe_insert('value',frame=f)
        scale=(.57+.43*c,.48+.52*c,.8+.2*c)
        rz=-.105*(1-c)+.031*sin(pi*q)
        pulse=.36*sin(2*pi*c)+.86*sin(2*pi*q)*sin(pi*q)
    else:
        delay=.034*abs(j-2.5)+.01*j
        q=arrival((t-delay)/(.90-delay))
        for k in o.data.shape_keys.key_blocks[1:4]:
            k.value*=.24+.76*q
            k.keyframe_insert('value',frame=f)
        scale=(.62+.38*c,.67+.33*c,.77+.23*c)
        rz=(.14*(1-c)+.039*(j-2.5)*sin(q*pi))
        pulse=.36*sin(2*pi*c)+.67*sin(pi*q)
    key(o,'scale',f,scale)
    key(o,'rotation_euler',f,(0,0,rz))
    key(extra[j][0],'value',f,1-q)
    key(extra[j][1],'value',f,pulse)
gpu()
if src.parent!=out: retime()
render()
