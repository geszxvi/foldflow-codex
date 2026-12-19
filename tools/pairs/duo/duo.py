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
    jewel=name.startswith('star')
    if jewel:
        from .atelier import atelier
        gem,obj,canopy=atelier(ctx,source)
        pg['imageStar']=1
        pg['trees']=2
    buf=hdr=ms=resolved=None
    pp['lens']=4
    pp['frost']=int(name.startswith('star'))
    def draw():
        nonlocal buf,hdr,ms,resolved
        final=ctx.fbo
        if not buf or buf.size!=final.size:
            if buf:
                buf.release();hdr.release()
            hdr=ctx.texture(final.size,4,dtype='f2')
            hdr.repeat_x=hdr.repeat_y=False
            buf=ctx.framebuffer([hdr])
            if jewel:
                if ms:
                    ms.release();resolved.release()
                ms=ctx.simple_framebuffer(final.size,components=4,samples=4,dtype='f2')
                resolved=ctx.framebuffer([ctx.texture(final.size,4,dtype='f2')])
        if jewel:
            ms.use();ms.clear(0,0,0,0,depth=1)
            for k in ('size','grow','unfold'):gem[k].value=pg[k].value
            ctx.enable(gl.DEPTH_TEST)
            obj.render()
            ctx.disable(gl.DEPTH_TEST)
            ctx.copy_framebuffer(resolved,ms)
            resolved.color_attachments[0].use(1)
            canopy.use(2)
        buf.use()
        for i,t in enumerate(textures):t.use(i)
        vao.render(vertices=3)
        final.use()
        hdr.build_mipmaps(max_level=8)
        hdr.use(4)
        screen.render(vertices=3)
    return pg,False,draw
