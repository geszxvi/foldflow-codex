from pathlib import Path
import numpy as np
from PIL import Image
import moderngl as gl
import sys
from motion import *
root=Path(__file__).parent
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
    vz=(.33+u()**2*5.7)*np.where(back,1.,.51)*(1.+.67*np.exp(-((t-2.33)/.59)**2))
    rad=(.0015+u()**5*.013)
    alpha=.28+.64*u()
    if kind==1:
        rad=.44+u()*1.34
        vz*=1.33
        alpha=(.14+.27*u())*np.where(back,1.,.38)
        vx+=side*(.66+u()*2.)
        vy+=.74
    if kind==2:
        x=u()*58-26
        y=-u()*66+11
        z=u()*16
        vx=-1.38+u()*.5
        vy=.91+u()*.29
        vz=-1.-.75*u()
        rad=.003+.015*u()**2
        alpha=.28+.55*u()
    return np.stack((x,y,z,t,vx,vy,vz,rad,u()*0+kind,alpha,u(),u()),1)
def forest():
    # irregularly spaced stands, branchlets lifted under a cap of snow
    trees=[]
    for i in range(580):
        x=rng.choice([-1,1])*rng.uniform(14,79)
        y=rng.uniform(-145,-15)
        if abs(x)<25 and y>-56:continue
        h=rng.uniform(3.,11.)*(.76+.24*cos(x*.21))
        n=1450
        v=distribution(n)
        ang=distribution(n)*tau
        radius=(.3+.64*distribution(n))*(1-v)**.76*h*.179
        px=x+radius*np.cos(ang)
        py=y+radius*np.sin(ang)
        pz=h*(v*.90+.10)-radius*.62-.42
        l=.20*distribution(n)**3+.05*np.cos(ang)+.075*v
        c=np.array([.094,.157,.21])+l[:,None]
        haze=min(.9,.22+.003*abs(y)+.002*abs(x))
        haze=1.-(1.-haze)*np.clip(pz/2.5,0,1)[:,None]
        c=c*(1.-haze)+np.array([.718,.78,.85])*haze
        zero=v*0
        trees.append(np.stack([px,py,pz,zero,zero,zero,zero,(1.-v*.86)*h*.036,zero+3,*c.T],1))
    return np.concatenate(trees)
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
trees=points(forest())
dust=points(np.concatenate([particles(13600,1),particles(187000,0),particles(27000,2)]))
quad=ctx.vertex_array(main,[])
def texture(f):
    i=Image.open(root/f).convert('RGB')
    t=ctx.texture(i.size,3,i.tobytes())
    t.build_mipmaps()
    return t
sky=texture('frames/dawn_0112.png')
ice=texture('snow_field_aerial_4k.jpg')
noise=ctx.texture((512,512),1,rng.integers(0,256,(512,512),dtype=np.uint8).tobytes())
paint=ctx.texture((W,H),4)
plate=ctx.texture((W,H),4)
for t in [sky,paint,plate]:t.repeat_x=t.repeat_y=False
base=ctx.framebuffer([plate])
film=ctx.simple_framebuffer((W,H))
ctx.blend_func=gl.SRC_ALPHA,gl.ONE_MINUS_SRC_ALPHA
for i,k in enumerate(['summit','ground','car','plate','noiseTex']):
    if k in main:main[k]=i
    if k in snow:snow[k]=i
def show(i,phone):
    t=clock(i)
    x,y,a,cam,b,p,f=shot(t)
    scale=1.-.46*sm((t-1.12)/1.31)+.052*sm((t-2.85)/1.13) if phone else 1.
    motion=(1.-.91*exp(-((t-86/60)/.128)**2))*(1.-sm((t-3.05)/.514))
    for shader in (snow,main):
        shader['cam']=cam
        shader['axis']=(-cos(b),-sin(b),0.)
        shader['dir']=(sin(b)*cos(p),-cos(b)*cos(p),sin(p))
        shader['roof']=(-sin(p)*sin(b),sin(p)*cos(b),cos(p))
        shader['body']=(x,y,a)
        shader['time']=t
        shader['blur']=motion
        shader['focal']=f*scale
    main['scale']=scale
    for j,tex in enumerate([sky,ice,paint,plate,noise]):tex.use(j)
    base.use()
    ctx.disable(gl.BLEND)
    main['stage']=0
    quad.render(vertices=3)
    ctx.enable(gl.BLEND)
    snow['layer']=0
    trees.render(mode=gl.POINTS)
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
        paint.write(Image.open(root/'cars'/f'{i}.png').convert('RGBA').tobytes())
        paint.build_mipmaps()
        for phone in range(1+int(crop)):
            path=target/f'{"p" if phone else "m"}{i}.png'
            out=show(i,phone)
            out.save(path,compress_level=1)
        print('DONE',i,flush=True)
if __name__=='__main__':render(root/sys.argv[1],list(map(int,sys.argv[2:])) or frames())
