import numpy as np,moderngl as gl
from PIL import Image
from pathlib import Path
from math import sin,cos,pi
def scene(ctx,name,source,vs):
    root=Path(__file__).parent
    mode={'abyss':0,'alpine':1,'arctic':2}[name]
    def photo(key):
        with Image.open(root/(key+'.png')) as im:
            t=ctx.texture(im.size,3,im.convert('RGB').tobytes(),alignment=1)
        t.repeat_x=t.repeat_y=False
        t.build_mipmaps()
        t.anisotropy=4
        return t
    tex=[photo(k) for k in [('ice','lake'),('coupe','lamp'),('wolf','face')][mode]]
    rng=np.random.default_rng(907)
    tex.append(ctx.texture((1024,1024),4,rng.integers(0,256,(1024,1024,4),dtype='u1').tobytes()))
    tex[2].build_mipmaps()
    common=source('stellar.glsl')+source('header.glsl')+'\n'
    pg=ctx.program(vertex_shader=source('camera.vert').replace('MODE',str(mode)),fragment_shader=common+source(name+'.frag'))
    m=336
    v=np.arange((m+1)**2,dtype='i4').reshape(m+1,m+1)[:-1,:-1].reshape(-1,1)
    faces=v+np.array((0,1,m+1,1,m+2,m+1),'i4')
    vao=ctx.vertex_array(pg,[],ctx.buffer(faces.tobytes()))
    snow=ctx.program(vertex_shader=source('snow.vert').replace('MODE',str(mode)),fragment_shader=source('snow.frag').replace('MODE',str(mode)))
    count=[6500,9200,11100][mode]
    flurries=ctx.vertex_array(snow,[(ctx.buffer(rng.random((count,8),dtype='f4').tobytes()),'4f 4f /i','seed','more')])
    shader=[pg,snow]
    if mode==0:
        from .shards import fractures
        ice=ctx.program(vertex_shader=source('shard.vert'),fragment_shader=common+source('shard.frag'))
        mesh=fractures(ctx,ice)
        shader.append(ice)
    for p in shader:
        for i,k in enumerate(['vista','macroTex','randTex','behind']):
            if k in p:p[k]=i
    def renderPass():
        f=ctx.fbo
        for t in tex:t.use(tex.index(t))
        for p in shader[1:]:
            for key in ['size','grow','unfold']:
                if key in p:p[key].value=pg[key].value
        if mode==0 and pg['unfold'].value<.82:
            if not getattr(draw,'buf',None) or draw.buf.size!=f.size:
                if getattr(draw,'buf',None):
                    draw.buf.release();draw.sky.release()
                draw.sky=ctx.texture(f.size,4)
                draw.sky.repeat_x=draw.sky.repeat_y=False
                draw.buf=ctx.framebuffer([draw.sky])
            draw.buf.use()
            vao.render()
            f.use()
            ctx.copy_framebuffer(f,draw.buf)
            draw.sky.build_mipmaps(max_level=6)
            draw.sky.use(3)
            ctx.enable(gl.DEPTH_TEST)
            mesh.render()
            ctx.disable(gl.DEPTH_TEST)
        else:vao.render()
        ctx.enable(gl.BLEND)
        ctx.blend_func=gl.SRC_ALPHA,gl.ONE_MINUS_SRC_ALPHA
        flurries.render(vertices=6,instances=count)
        ctx.disable(gl.BLEND)
    resolve=ctx.program(vertex_shader=vs,fragment_shader="""#version 430
      uniform sampler2D s0,s1,s2;
      out vec4 res;
      void main(){ivec2 p=ivec2(gl_FragCoord.xy);res=texelFetch(s0,p,0)*.26+texelFetch(s1,p,0)*.48+texelFetch(s2,p,0)*.26;}""")
    for j in range(3):resolve['s'+str(j)]=j+4
    quad=ctx.vertex_array(resolve,[])
    def draw():
        f=ctx.fbo
        if not hasattr(draw,'motion') or draw.motion[0]==draw.motion[2]:
            renderPass()
            return
        if not getattr(draw,'imgs',None) or draw.imgs[0].size!=f.size:
            for img in getattr(draw,'imgs',[]):
                img.color_attachments[0].release();img.depth_attachment.release();img.release()
            draw.imgs=[ctx.framebuffer([ctx.texture(f.size,4)],ctx.depth_renderbuffer(f.size)) for j in range(3)]
        for j,sample in enumerate(draw.motion):
            pg['grow'].value,pg['unfold'].value=sample
            draw.imgs[j].use()
            draw.imgs[j].clear(0,0,0,1,depth=1.)
            renderPass()
        for j,img in enumerate(draw.imgs):img.color_attachments[0].use(j+4)
        f.use();quad.render(vertices=3)
    return pg,False,draw
