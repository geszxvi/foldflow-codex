import numpy as np,moderngl as gl
from . import valley as geo
from noel2 import alpine, pine
from math import sin,cos
def environment(ctx,name,source,vs):
    train=name.startswith("express")
    car,trees=geo.build(train)
    lights=pine.lights(ctx)
    rng=np.random.default_rng(411)
    arrays=[]
    for typ,geometry,moving in [('SOLID',alpine.faces,0),('GROVE',trees,0),('BALL',alpine.spheres,0),('SPRIG',alpine.sprigs,0),('SOLID',car[0] if train else [],1),('BALL',car[1] if train else [],1)]:
        if not len(geometry):continue
        vert=source('world.vert').replace('#version 430','#version 430\n#define '+typ)
        pr=ctx.program(vertex_shader=vert,fragment_shader=source('world.frag'))
        data=ctx.buffer(np.asarray(geometry,'f4'))
        pr['randTex']=0;pr['glow']=1;pr['express']=int(train)
        if typ=='SOLID':layout=[(data,'4f','vertex')]
        elif typ=='BALL':layout=[(ctx.buffer(pine.sphere()),'3f','direction'),(data,'3f 3f f /i','origin','radii','material')]
        elif typ=='GROVE':layout=[(ctx.buffer(geo.forest()),'4f','vertex'),(data,'4f /i','root4')]
        else:layout=[(ctx.buffer(pine.fir(83,rng)),'3f','basis'),(data,'3f 3f 2f /i','root','tip','attr')]
        arrays.append((pr,ctx.vertex_array(pr,layout),1 if typ=='SOLID' else len(geometry),moving))
    pg=ctx.program(vertex_shader=vs,fragment_shader=source('stellar.glsl')+('#define RAIL\n' if train else '')+source('snow.frag'))
    pg['town']=2
    terrain=ctx.texture((8192,1728),4,dtype='f2')
    terrain.repeat_x=terrain.repeat_y=False
    landscape=ctx.framebuffer([terrain])
    world=ctx.program(vertex_shader=vs,fragment_shader=source('stellar.glsl')+source('alps.frag'))
    world['randTex']=0
    mountain=ctx.vertex_array(world,[])
    pg['alps']=3
    built=False
    vao=ctx.vertex_array(pg,[])
    model=tex=depth=None
    def render(target,rnd):
        nonlocal model,tex,depth,built
        if not built:
            rnd.use(0);landscape.use();mountain.render(vertices=3);terrain.build_mipmaps();built=True
        terrain.use(3)
        if not model or model.size!=target.size:
            if model:model.release();tex.release();depth.release()
            tex=ctx.texture(target.size,4,dtype='f2')
            tex.repeat_x=tex.repeat_y=False
            depth=ctx.depth_renderbuffer(tex.size)
            model=ctx.framebuffer([tex],depth)
        model.use();model.clear(0,0,0,0,depth=1.);ctx.enable(gl.DEPTH_TEST)
        g,u=pg['grow'].value,pg['unfold'].value
        mobile=u if target.size[0]<1400 else 0
        t=.381*g+.619*u
        carx=12.-28.*t
        if train:
            a=1.24-.29*g-.69*u+.37*mobile
            dist=10.6+10.2*g+35.*u+7.*mobile
            aim=(carx+1.6+1.05*g+7.61*u-5.*mobile,2.38+.2*g-1.11*u,0.)
            camera=aim[0]-dist*sin(a),3.29+1.35*g+3.46*u,dist*cos(a)
            lens=1.93
        else:
            a=-.42+.305*g+.195*u
            dist=2.53+5.33*g+7.1*u
            aim=(.008+.06*g+1.25*u-.82*mobile,2.23+1.06*g+1.3*u,0.)
            camera=aim[0]+sin(a)*dist,2.07+.45*g+.26*u,cos(a)*dist
            lens=2.08
        rnd.use(0);lights.use(1)
        for pr,mesh,amount,moving in arrays:
            for k,val in [('camera',camera),('aim',aim),('lens',lens),('size',target.size),('t',t),('train',carx*moving)]:
                if k in pr:pr[k].value=val
            mesh.render(instances=amount)
        ctx.disable(gl.DEPTH_TEST)
        target.use()
        tex.build_mipmaps(0,7);tex.use(2)
        for k,v in [('camera',camera),('aim',aim),('lens',lens),('carx',carx)]:
            if k in pg:pg[k].value=v
        vao.render(vertices=3)
    return pg,render
