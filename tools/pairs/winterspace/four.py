import numpy as np,moderngl as gl
def scene(ctx,name,source,vs):
    winter=name.startswith(('polar','express'))
    if winter:
        from .winter import environment
        pg,render=environment(ctx,name,source,vs)
    else:
        pg=ctx.program(vertex_shader=vs,fragment_shader=source('stellar.glsl')+('#define PARADE\n' if name.startswith('parade') else '')+source('space.frag'))
    pp=ctx.program(vertex_shader=vs,fragment_shader=source('film.frag'))
    screen=ctx.vertex_array(pp,[])
    if not winter:vao=ctx.vertex_array(pg,[])
    noise=np.random.default_rng(4118).integers(0,256,(1024,1024,4),dtype='u1')
    textures=[ctx.texture((1024,1024),4,noise.tobytes())]
    textures[0].build_mipmaps()
    pg['randTex']=0
    if not winter:
        from PIL import Image
        from orbit import root
        Image.MAX_IMAGE_PIXELS=250000000
        def add(key,im,wrap=False):
            if key not in pg:return
            tx=ctx.texture(im.size,len(im.getbands()),im.tobytes())
            tx.repeat_x=wrap
            tx.repeat_y=False
            tx.build_mipmaps()
            tx.anisotropy=4
            pg[key]=len(textures)
            textures.append(tx)
        add('jove',Image.open(root/"jup.png").convert("RGB"),True)
        add('eu',Image.open(root/"19048.jpg").convert("RGB"))
        if name.startswith('parade'):
            add('rust',Image.open(root/"00407.jpg").convert("RGB"))
            add('earth',Image.open(root/"land.jpg.12288.png").resize((4096,2048)),True)
            add('cloud',Image.open(root/"cloud.tif.8192.png").resize((4096,2048)),True)
            strip=np.median(np.asarray(Image.open(root/'rings.jpg').crop((0,708,12126,732))),axis=0).astype('u1')
            add('ring',Image.fromarray(np.tile(strip[None,:,:],(4,1,1))))
            add('stone',Image.open(root/'ice.jpg').crop((100,96,3700,1896)).convert('L'),True)
    buf=hdr=None
    pp['lens']=4
    pp['frost']=int(winter)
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
        if winter:render(buf,textures[0])
        else:vao.render(vertices=3)
        final.use()
        hdr.build_mipmaps(max_level=8)
        hdr.use(4)
        screen.render(vertices=3)
    return pg,False,draw

