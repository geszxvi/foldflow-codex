from math import cos,sin,pi
import random, numpy as np,moderngl as gl
def crystal(ctx):
    rng=random.Random(582)
    U=rng.uniform
    lines=[]
    def fern(x,y,angle,length,w,curve,t,span,depth):
        count=[1,6,14,32,55][depth]
        for j in range(count):
            u=j/count
            a=angle+u*curve+U(-.019,.019)
            dx,dy=length*cos(a)/count,length*sin(a)/count
            r=w*(1.-.86*u**1.5)
            t0=t+span*u
            lines.append([x,y,x+dx*1.03,y+dy*1.03,r,t0,span/count,U(.24,.98)])
            if depth and length>.012 and j>0 and rng.random()<.93:
                for s in (-1,1):
                    if rng.random()<.19: continue
                    side=length*U(.12,.38)*(1.-u)**.66
                    if side<.004:continue
                    f=(depth>=3)
                    fern(x,y,a+s*U(.63,1.08),side,max(.00034,r*U(.19,.62)),s*U(-.59,.05) if f else .0,t0,span*side/length*.95,depth-1)
            x+=dx;y+=dy
    for x,y,a,d,w,b,t,span in [
        (-.39,.99,-.48,1.2,.015,-1.69,-.27,.96),
        (.4,-.96,2.77,.99,.011,-1.75,-.16,.85),
        (.55,.81,-2.61,.91,.008,.38,-.16,.83),
        (-.51,-.82,1.85,.94,.012,-1.53,-.17,.92),
        (-.88,.17,-1.35,1.05,.014,1.33,.16,.68),
        (.97,-.39,1.55,1.17,.014,.91,.17,.77),
        (-.78,.76,-1.93,.84,.008,.63,.24,.68),
        (.04,1.01,-.17,1.03,.009,-1.35,.03,.87),
        (-.91,-.89,.44,1.11,.009,-.61,.29,.62),
        (.85,-.97,2.73,.69,.005,-1.57,.14,.65),
        (-.46,.01,-.24,.72,.01,-.89,.38,.53)
    ]:fern(x,y,a,d,w,b,t,span,3)
    for i in range(22):
        a=i*pi/11.
        x=.97*cos(a); y=1.04*sin(a)
        fern(x,y,a+pi+U(-.46,.46),U(.31,.71),U(.003,.011),U(-1.35,.88),U(-.29,.19),U(.37,.84),3)
    for x,y,r,t in [(.044,.075,.402,.435),(-.32,.56,.14,.15),(.39,-.52,.115,.11),(-.6,-.48,.152,.49),(.58,.39,.09,.4),(-.13,-.73,.05,.22)]:
        for i in range(6):
            a=i*pi/3+.26
            fern(x,y,a,r,r*.062,0.,t,.38*r/.368,0)
            for u,ratio in [(.14,.16),(.32,.23),(.4,.344),(.56,.27),(.61,.235),(.75,.16),(.88,.09)]:
                for s in (-1,1):
                    fern(x+u*r*cos(a),y+u*r*sin(a),a+s*pi/3,r*ratio,r*.03,0.,t+.38*u*r/.368,ratio*.32*r/.368,1)
            for u in [.12,.21,.24,.49,.79]:
                q=a+2*pi/3
                rr=.55 if u>.32 else 1.
                for side in (-1,1):
                    q=a+side*2*pi/3
                    fern(x+u*r*cos(a),y+u*r*sin(a),q,r*u*.51*rr,r*.012,0,t+u*.44,rr*.1,0)
            for s in (-1,1):
                for v in [.06,.21,.33,.5,.7,.87]:
                    b=a+s*pi/3
                    def branch(l,z,w,d):
                        fern(x+v*r*cos(a)+l*r*cos(b),y+v*r*sin(a)+l*r*sin(b),z,r*d,r*w,0,t+.43*(l+v),.47*d,1)
                    branch(0,b,.019,.37*(1.-v)**.6)
                    for j in range(1,5):
                        branch(j*.047*(1.-v)**.6,a,.011,.115*(1.-v)**.6)
    pg=ctx.program(vertex_shader="""#version 430
    in vec4 pts,attr;
    out vec4 payload;
    void main(){
       int i=gl_VertexID%6;
       float u=float(i==1||i==2||i==4);
       float v=(i==2||i==4||i==5)?1.:-1.;
       vec2 dir=normalize(pts.zw-pts.xy);
       vec2 p=mix(pts.xy,pts.zw,u)+vec2(-dir.y,dir.x)*attr.x*v*(1.-.32*u);
       float t=attr.y+attr.z*u;
       gl_Position=vec4(p/1.065,t-.38,1.);
       payload=vec4(v,t,dot(dir,vec2(.73,.68)),attr.w);
    }""",fragment_shader="""#version 430
    in vec4 payload;
    out vec4 frag;
    void main(){
        float x=payload.x;
        frag=vec4(1.-abs(x),payload.y,(x<0.?-1.:1.)*payload.z,payload.w);
    }""")
    vao=ctx.vertex_array(pg,[(ctx.buffer(np.asarray(lines,'f4')),'4f 4f /i','pts','attr')])
    tex=ctx.texture((4096,4096),4,dtype='f2')
    buf=ctx.framebuffer([tex],ctx.depth_renderbuffer(tex.size))
    buf.use();buf.clear(0,2,0,0,depth=1)
    ctx.enable(gl.DEPTH_TEST)
    vao.render(vertices=6,instances=len(lines))
    ctx.disable(gl.DEPTH_TEST)
    tex.build_mipmaps()
    return tex
