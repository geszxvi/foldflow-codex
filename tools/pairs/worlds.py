"""Cinematic environments. Texture coordinates are authored against the original art files."""
from pathlib import Path
import numpy as np,subprocess as sp,os,struct
base=Path(__file__).resolve().parent
def picture(ctx,name):
    path=base/'art'/(name+'.png')
    dims=struct.unpack('>II',path.read_bytes()[16:24])
    data=sp.check_output([os.getenv("FFMPEG","ffmpeg"),'-v','error','-i',path,'-frames:v','1','-pix_fmt','rgb24','-f','rawvideo','-'])
    tex=ctx.texture(dims,3,data,alignment=1)
    tex.repeat_x=tex.repeat_y=False
    tex.build_mipmaps()
    return tex
def scene(ctx,name,source,vs):
    if name=='beyond_v1':
        prog=ctx.program(vertex_shader=vs,fragment_shader=source('beyond.frag'))
        vao=ctx.vertex_array(prog,[])
        gate=picture(ctx,'gate');city=picture(ctx,'city')
        prog['gate'].value=0;prog['city'].value=1
        def draw():
            gate.use(0);city.use(1);vao.render(vertices=3)
        return prog,False,draw
    return ocean(ctx,source,vs)

def ocean(ctx,source,vs):
    import moderngl as gl
    shared=source('water.glsl')
    def frag(f):return source(f).replace('// WATER',shared)
    sea=ctx.program(vertex_shader=vs,fragment_shader=frag('ocean.frag'))
    plane=ctx.vertex_array(sea,[])
    prog=ctx.program(vertex_shader=source('leviathan.vert'),fragment_shader=frag('leviathan.frag'))
    iris=picture(ctx,'eye')
    prog['iris'].value=0
    vertices=[];faces=[]
    offset=0
    for part in range(5):
        n,m=(520,256) if part==0 else (144,48)
        uv=np.mgrid[0:n+1,0:m+1].reshape(2,-1).T/[n,m]
        vertices.append(np.column_stack((uv,np.full(len(uv),part))))
        first=np.arange((n+1)*(m+1)).reshape(n+1,m+1)[:-1,:-1].reshape(-1,1)
        faces.append(offset+first+np.array([[0,m+1,m+2,0,m+2,1]]))
        offset+=len(uv)
    whale=ctx.vertex_array(prog,[(ctx.buffer(np.vstack(vertices).astype('f4',order='C')),'3f','param')],
                           ctx.buffer(np.vstack(faces).astype('i4')))
    def draw():
        for key in ('grow','unfold','size'):sea[key].value=prog[key].value
        ctx.disable(gl.DEPTH_TEST)
        plane.render(vertices=3)
        ctx.enable(gl.DEPTH_TEST)
        iris.use(0)
        whale.render()
    return prog,True,draw

