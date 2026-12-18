from math import cos,sin,pi
import random,numpy as np,moderngl as gl
def create(ctx):
    rng=random.Random(2179)
    U=rng.uniform
    shoots=[]
    def sprig(x,y,z,a,d,rank):
        bend=U(-.45,.46)
        for j in range(13):
            f=j/13
            b=a+bend*f
            X=x+cos(b)*d/13; Y=y+sin(b)*d/13
            if rank:
                for s in (-1,1):
                    if U(0,1)<.22:continue
                    sprig(X,Y,z+U(-.15,.15),b+s*U(.39,1.14),d*U(.22,.484)*(1.-f*.63),rank-1)
            else:
                for k in range(7):
                    q=b+U(-1.63,1.63)
                    l=U(.027,.059)*(.95-.38*f)
                    shoots.append([X,Y,X+l*cos(q),Y+l*sin(q),z+U(-.05,.05),U(0,1),U(.001,.00251)])
            x=X;y=Y
    for x,y,z,a,d in [(-.72,-1.07,.2,.39,.69),(.64,-1.13,.37,2.553,.64),(-.87,-.71,-.58,.383,.61),(.89,-.59,-.84,2.94,.72),(-.9,1.2,-.77,-.74,.61),(.99,1.,-.8,3.546,.52)]:
        sprig(x,y,z,a,d,2)
    prog=ctx.program(vertex_shader="""#version 430
     in vec4 pts;in vec3 info;
     out vec3 shade;
     void main(){
       int i=gl_VertexID%3;
       vec2 dir=normalize(pts.zw-pts.xy);
       float s=i==0?-1.:i==1?1.:0.;
       vec2 p=i==2?pts.zw:pts.xy+s*vec2(dir.y,-dir.x)*info.z;
       gl_Position=vec4(p/1.26,-info.x*.7,1.);
       shade=vec3(s,info.xy);
     }""",fragment_shader="""#version 430
     in vec3 shade;
     out vec4 color;
     void main(){
       float d=shade.y;
       vec3 c=mix(vec3(.002,.021,.022),vec3(.11,.24,.25),pow(shade.z,3.));
       c*=.23+.82*abs(shade.x);
       if(shade.z>.83)c+=vec3(.22,.39,.56)*pow(abs(shade.x),3.);
       c*=.3+max(0.,d);
       color=vec4(c,1);
     }""")
    vao=ctx.vertex_array(prog,[(ctx.buffer(np.asarray(shoots,'f4')),'4f 3f /i','pts','info')])
    res=4096
    tex=ctx.texture((res,res),4)
    buf=ctx.framebuffer([tex],ctx.depth_renderbuffer(tex.size))
    buf.use();buf.clear(0,0,0,0,depth=1)
    ctx.enable(gl.DEPTH_TEST)
    vao.render(vertices=3,instances=len(shoots))
    ctx.disable(gl.DEPTH_TEST)
    tex.build_mipmaps()
    return tex
