from pathlib import Path
import numpy as np
from math import sin,cos,pi
import moderngl as gl
from . import alpine
def sphere():
    m,n=12,9
    vs=[]
    for i in range(m):
        for j in range(n):
            for x,y in [(0,0),(1,0),(0,1),(0,1),(1,0),(1,1)]:
                a=(i+x)*2*pi/m; b=(j+y)*pi/n
                vs.append([sin(a)*sin(b),cos(b),cos(a)*sin(b)])
    return np.asarray(vs,'f4')
def fir(n,rng):
    # Radial phyllotaxis. Each needle is a tapered blade.
    out=[]
    for i in range(n):
        theta=2.399963*i
        f=i/n
        l=float(rng.uniform(.49,1.14))*(1.-f**5*.62)
        w=.036 if n>70 else .13
        x,y=cos(theta),sin(theta)
        out.extend(((x*.048-y*w,y*.048+x*w,f),(x*.048+y*w,y*.048-x*w,f),(l*x,l*y,f+.26)))
    return np.asarray(out,'f4')
def lights(ctx):
    # Static radiance from the tree lights, house windows and lamps.
    field=np.zeros((128,128,192),np.float32)
    kernels={}
    def splat(x,y,z,k,a):
        i,j,l=int(x*16+96),int(y*16),int(z*16+64)
        if i<0 or j<0 or l<0 or i>=192 or j>=128 or l>=128:return
        if k not in kernels:
            Z,Y,X=np.mgrid[-k:k+1,-k:k+1,-k:k+1]
            d=(X*X+Y*Y+Z*Z)/(k*k)
            kernels[k]=((np.maximum(0,1.-d)**2)/(1.+d*19.)).astype('f4')
        b=np.array([l,j,i]);lo=np.maximum(0,b-k);hi=np.minimum(field.shape,b+k+1)
        def sl(start,end):return tuple(slice(x,y) for x,y in zip(start,end))
        field[sl(lo,hi)]+=a*kernels[k][sl(lo-b+k,hi-b+k)]
    for x,y,z,r,_,_,m in alpine.spheres:
        if m in (10,11,13):splat(x,y,z,5,.57)
    for s in (-1,1):
        for j in range(3):splat(s*(2.18+j*.51),2.,2.72-j*2.08,23,1.1)
        for k in (-1,0,1):
            for y in (.63,2.18,3.27):
                splat(s*(3.94+1.061*k),y,-1.34 if s>0 else -2.05,16,2.56)
    splat(0.,6.38,0.,12,1.66)
    tex=ctx.texture3d((192,128,128),1,field.astype('f2').tobytes(),dtype="f2")
    tex.repeat_x=tex.repeat_y=tex.repeat_z=False
    return tex
def scene(ctx,source,vs):
    if not alpine.faces:alpine.build()
    rng=np.random.default_rng(108)
    glow=lights(ctx)
    from . import canopy
    firs=canopy.create(ctx)
    noise=ctx.texture((1024,1024),4,rng.integers(0,256,(1024,1024,4),dtype='u1').tobytes())
    arrays=[]
    for typ,geometry in [('SOLID',alpine.faces),('BALL',alpine.spheres),('SPRIG',alpine.sprigs),('SPRIG',alpine.twigs)]:
        vert=source('pine.vert').replace('#version 430','#version 430\n#define '+typ)
        pr=ctx.program(vertex_shader=vert,fragment_shader=source('pine.frag'))
        data=ctx.buffer(np.asarray(geometry,'f4'))
        pr['randTex'].value=0
        pr['glow'].value=1
        if typ=='SOLID':layout=[(data,'4f','vertex')]
        elif typ=='BALL':layout=[(ctx.buffer(sphere()),'3f','direction'),(data,'3f 3f f /i','origin','radii','material')]
        else:
            needles=fir(118 if geometry is alpine.sprigs else 11,rng)
            layout=[(ctx.buffer(needles),'3f','basis'),(data,'3f 3f 2f /i','root','tip','attr')]
        arrays.append((pr,ctx.vertex_array(pr,layout),1 if typ=='SOLID' else len(geometry)))
    res=3240
    town=ctx.texture((res,res),4,dtype='f2')
    town.repeat_x=town.repeat_y=False
    depth=ctx.depth_texture((res,res))
    depth.compare_func=''
    buf=ctx.framebuffer([town],depth)
    pg=ctx.program(vertex_shader=vs,fragment_shader=source('stellar.glsl')+source('globe.frag'))
    vao=ctx.vertex_array(pg,[])
    for id,n in enumerate(['randTex','glow','town','zbuf','firs']):
        if n in pg:pg[n].value=id
    def draw():
        g=pg['grow'].value;u=pg['unfold'].value
        old=ctx.fbo
        noise.use(0);glow.use(1)
        buf.use();buf.clear(0,0,0,0,depth=1)
        ctx.enable(gl.DEPTH_TEST)
        angle=-.408+.274*g+.163*u
        d=15.4-3.1*g-3.72*u
        for pr,mesh,instances in arrays:
            pr['camera'].value=sin(angle)*d,5.32-1.22*g-2.39*u,cos(angle)*d
            pr['lens'].value=1.974+.085*u
            if 't' in pr:pr['t'].value=.43*g+.71*u
            mesh.render(instances=instances)
        ctx.disable(gl.DEPTH_TEST)
        town.build_mipmaps(0,8)
        old.use()
        town.use(2);depth.use(3);firs.use(4)
        vao.render(vertices=3)
    return pg,False,draw
