from pathlib import Path
import os
import numpy as np
from PIL import Image
import moderngl as gl
import sys
from motion import *
root=Path(__file__).resolve().parent
car_dir=Path(os.environ.get("DRIFT_CARS",root/"cars"))
rng=np.random.default_rng(42)
def distribution(n):return rng.uniform(size=n)
def particles(n,kind):
    u=lambda:distribution(n)
    t=u()*5.72-1.6
    spr=rng.normal(size=n)
    side=rng.choice([-1,1],n)
    back=u()>.2
    pts=np.array([shot(i)[:3] for i in t])
    x,y,a=pts.T
    off=np.where(back,.97,-1.47)+.08
    j=side*.80+spr*.074
    x+=np.cos(a)*j-off*np.sin(a)
    y+=np.sin(a)*j+off*np.cos(a)
    z=u()*.035+.018
    vx=side*(.8+3.1*u())-np.sin(a)*6.8+spr*.5
    vy=1.+u()*5.
    strength=np.clip((t+.07)/1.8,0.,1.)
    vz=(.23+u()**2*5.7)*np.where(back,1.,.51)*(.28+.53*strength+.48*np.exp(-((t-2.53)/.58)**2))
    rad=(.0015+u()**5*.013)
    alpha=.28+.64*u()
    if kind==1:
        rad=(.275+u()*1.36)*(.65+.35*strength)
        vz*=1.33
        alpha=(.132+.24*u())*np.where(back,1.,.41)
        vx+=side*(.66+u()*2.)
        vy+=.74
        vx*=.52+.48*strength
    if kind==2:
        x=u()*58-26
        y=-u()*66+11
        z=u()*16
        vx=-1.38+u()*.5
        vy=.91+u()*.29
        vz=-1.-.75*u()
        rad=.003+.019*u()**2
        alpha=.28+.55*u()
    return np.stack((x,y,z,t,vx,vy,vz,rad,u()*0+kind,alpha,u(),u()),1)
W,H=2256,2520
ctx=gl.create_standalone_context(require=430)
ctx.enable(gl.PROGRAM_POINT_SIZE)
def program(vert,frag):
    return ctx.program(vertex_shader=vert,fragment_shader=(root/frag).read_text())
main=program("""#version 430
void main(){gl_Position=vec4((gl_VertexID==1)?3.:-1.,(gl_VertexID==2)?3.:-1.,0.,1.);}""","pass.glsl")
snow=program((root/'powder.vert').read_text(),'powder.frag')
def points(items):
    buf=ctx.buffer(items.astype('f4').tobytes())
    return ctx.vertex_array(snow,[(buf,'4f 4f 4f','spawn','speed','look')])
import land
alpine=program((root/'pass.vert').read_text(),'land.frag')
calls=land.builds(ctx,alpine)
alpine['noiseTex']=4
alpine['roadgrain']=1
dust=points(np.concatenate([particles(13600,1),particles(187000,0),particles(27000,2)]))
quad=ctx.vertex_array(main,[])
def texture(f):
    i=Image.open(root/f).convert('RGB')
    t=ctx.texture(i.size,3,i.tobytes())
    t.build_mipmaps()
    return t
sky=ctx.texture((W,H),4)
depth=ctx.depth_texture((W,H))
depth.compare_func=''
depth.repeat_x=depth.repeat_y=False
env=ctx.framebuffer([sky],depth)
ice=texture('snow_field_aerial_4k.jpg')
normal=texture('snow_field_aerial_4k_normal.jpg')
ridge=texture('alps.jpg')
forest=texture('forest.png')
cloud=texture('sky.png')
ridge.repeat_x=ridge.repeat_y=forest.repeat_y=False
noise=ctx.texture((512,512),1,rng.integers(0,256,(512,512),dtype=np.uint8).tobytes())
paint=ctx.texture((W,H),4,bytes(W*H*4))
plate=ctx.texture((W,H),4)
for t in [sky,paint,plate]:t.repeat_x=t.repeat_y=False
base=ctx.framebuffer([plate])
lens=ctx.texture((W,H),4)
lens.repeat_x=lens.repeat_y=False
focus_buffer=ctx.framebuffer([lens])
main['lens']=11
film=ctx.simple_framebuffer((W,H))
ctx.blend_func=gl.SRC_ALPHA,gl.ONE_MINUS_SRC_ALPHA
for i,k in enumerate(['land','ground','car','plate','noiseTex','depthTex','normalMap','ridge','forest','clouds']):
    if k in main:main[k]=i
    if k in snow:snow[k]=i
# Project the actual canopy onto the road from the solar elevation.
shade=ctx.texture((2048,4096),1)
shade.repeat_x=shade.repeat_y=False
shadow_pass=ctx.framebuffer([shade])
shadow_pass.use()
shadow_pass.clear()
alpine['lightPass']=1
for vao,count in calls:vao.render(instances=count)
alpine['lightPass']=0
shade.build_mipmaps()
shade.use(10)
main['shade']=10
def show(i,phone):
    t=clock(i)
    x,y,a,cam,b,p,f=shot(t)
    scale=1.-.11*sm((t-.97)/.62)-.389*sm((t-1.55)/1.22)+.083*sm((t-2.88)/.835) if phone else 1.
    motion=(1.-sm((t-3.055)/.501))
    if i<0:motion=1.-sm((-i-61)/52)
    if i>=113 and not phone:motion*=sm((i-113)/15)
    for shader in (snow,main,alpine):
        shader['cam']=cam
        shader['axis']=(-cos(b),-sin(b),0.)
        shader['dir']=(sin(b)*cos(p),-cos(b)*cos(p),sin(p))
        shader['roof']=(-sin(p)*sin(b),sin(p)*cos(b),cos(p))
        if shader!=alpine:
            shader['body']=(x,y,a)
            shader['time']=t
            shader['blur']=motion
        shader['focal']=f*scale
    main['scale']=scale
    # Virtual shutter belongs to the physical pass, even as the playback eases out.
    delta=.019*(.55+.45*motion)
    c0,a0,p0=shot(t-delta)[3:6]
    c1,a1,p1=shot(t+delta)[3:6]
    main['velocity']=tuple(v-u for u,v in zip(c0,c1))
    main['turn']=(-cos(b)*(p1-p0),-sin(b)*(p1-p0),a1-a0)
    for j,tex in enumerate([sky,ice,paint,plate,noise,depth,normal,ridge,forest,cloud]):tex.use(j)
    env.use()
    env.clear()
    ctx.disable(gl.BLEND)
    main['stage']=0
    quad.render(vertices=3)
    ctx.enable(gl.DEPTH_TEST)
    for vao,count in calls:vao.render(instances=count)
    ctx.disable(gl.DEPTH_TEST)
    sky.build_mipmaps()
    sky.use(0)
    focus_buffer.use()
    main['stage']=3
    quad.render(vertices=3)
    lens.build_mipmaps()
    lens.use(11)
    base.use()
    main['stage']=4
    quad.render(vertices=3)
    ctx.enable(gl.BLEND)
    snow['layer']=0
    dust.render(mode=gl.POINTS)
    main['stage']=1
    quad.render(vertices=3)
    snow['layer']=1
    dust.render(mode=gl.POINTS)
    film.use()
    ctx.disable(gl.BLEND)
    plate.build_mipmaps()
    plate.use(3)
    main['stage']=2
    quad.render(vertices=3)
    viewport=(588,0,1080,H) if phone or i<0 else (0,0,W,H)
    im=Image.frombytes('RGB',viewport[2:],film.read(viewport=viewport,components=3))
    if not phone and 0<i<113:im=im.crop((588,0,1668,H))
    return im
def render(target,steps):
    target.mkdir(exist_ok=True)
    for i in steps:
        crop=i>=88
        if all((target/f'{s}{i}.png').exists() for s in (['m','p'] if crop else ['m'])):continue
        img=Image.open(car_dir/f'{i}.png').convert('RGBA')
        assert img.size==(2256,1033)
        paint.write(img.tobytes(),viewport=(0,1034,2256,1033))
        paint.build_mipmaps()
        for phone in range(1+int(crop)):
            path=target/f'{"p" if phone else "m"}{i}.png'
            out=show(i,phone)
            out.save(path,compress_level=1)
        print('DONE',i,flush=True)
if __name__=='__main__':render(root/sys.argv[1],list(map(int,sys.argv[2:])) or frames())
