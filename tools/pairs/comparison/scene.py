import numpy as np,moderngl as gl
def scene(ctx,name,source,vs):
    pg=ctx.program(vertex_shader=vs,fragment_shader=source('stellar.glsl')+source(name+'.frag'))
    pp=ctx.program(vertex_shader=vs,fragment_shader=source('film.frag'))
    screen=ctx.vertex_array(pp,[])
    vao=ctx.vertex_array(pg,[])
    noise=np.random.default_rng(4118).integers(0,256,(1024,1024,4),dtype='u1')
    textures=[ctx.texture((1024,1024),4,noise.tobytes())]
    textures[0].build_mipmaps()
    pg['randTex']=0
    if name.startswith('hoar'):
        from .ice import crystal
        textures.append(crystal(ctx))
        pg['ice']=1
    buf=hdr=None
    pp['lens']=4
    pp['frost']=int(name.startswith('hoar'))
    def draw():
        nonlocal buf,hdr
        final=ctx.fbo
        if not buf or buf.size!=final.size:
            if buf:
                buf.release();hdr.release()
            hdr=ctx.texture(final.size,4,dtype='f2')
            hdr.repeat_x=hdr.repeat_y=False
            buf=ctx.framebuffer([hdr])
        buf.use()
        for i,t in enumerate(textures):t.use(i)
        vao.render(vertices=3)
        final.use()
        hdr.build_mipmaps(max_level=8)
        hdr.use(4)
        screen.render(vertices=3)
    return pg,False,draw
