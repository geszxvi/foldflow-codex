import numpy as np
def scene(ctx,name,source,vs):
    ident=name.split('_')[0]
    frag=source("stellar.glsl")+source(ident+".frag")
    pg=ctx.program(vertex_shader=vs,fragment_shader=frag)
    vao=ctx.vertex_array(pg,[])
    textures=[]
    rng=np.random.default_rng(4118)
    noise=ctx.texture((1024,1024),4,rng.integers(0,256,(1024,1024,4),dtype='u1').tobytes())
    noise.build_mipmaps()
    textures.append(noise)
    if 'randTex' in pg:pg['randTex']=0
    if ident=='hoarfrost':
        from ice import crystal
        textures.append(crystal(ctx))
        pg['ice'].value=1
    if ident=='noel':
        from village import village
        town,paint=village(ctx,source)
        textures.append(town)
        pg['town'].value=1
    def draw():
        if ident=='noel':paint(pg['grow'].value,pg['unfold'].value)
        for i,t in enumerate(textures):t.use(i)
        vao.render(vertices=3)
    return pg,False,draw
