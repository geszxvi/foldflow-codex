from math import sin,cos,pi,sqrt
import random,numpy as np,moderngl as gl
def village(ctx,source):
    rnd=random.Random(921)
    U=rnd.uniform
    vertices=[]
    def tri(a,b,c,col):
        vertices.extend(((*a,*col),(*b,*col),(*c,*col)))
    def face(a,b,c,d,col):
        tri(a,b,c,col);tri(a,c,d,col)
    snow=(.69,.815,1.)
    night=(.027,.049,.10)
    bark=(.14,.074,.061)
    gold=(6.,2.74,.44)
    flame=(9.,4.7,1.05)
    ice=(.2,.35,.62)
    def ball(x,y,z,r,col):
        up=(x,y+r,z);down=(x,y-r,z)
        for a,b in [((r,0),(0,r)),((0,r),(-r,0)),((-r,0),(0,-r)),((0,-r),(r,0))]:
            l=x+a[0],y,z+a[1];m=x+b[0],y,z+b[1]
            tri(l,m,up,col);tri(m,l,down,col)
    def box(x,y,z,w,h,d,c):
        lo=[(x+i*w*.5,y,z+j*d*.5) for i,j in [(-1,1),(1,1),(1,-1),(-1,-1)]]
        hi=[(a,b+h,k) for a,b,k in lo]
        face(*hi,c)
        for i in range(4):face(lo[i-1],lo[i],hi[i],hi[i-1],c)
    def tree(x,z,h,festive=False):
        box(x,0,z,h*.045,h*.91,h*.05,bark)
        count=20 if festive else 11
        for layer in range(count):
            u=layer/count
            w=(1.-u)**.8*h*(.309 if festive else .221)
            y=(.066+.895*u)*h
            n=55 if festive else 21
            off=U(0,6.28)
            for i in range(n):
                a=off+2*pi*i/n
                length=w*U(.72,1.07)
                tip=y+U(-.024,.016)*h*(1.-u)
                top=min(y+h*.24,h*1.03)
                def point(r,b,e):return (x+r*cos(a+b),e,z+r*sin(a+b))
                left=point(.83*length,-4.8/n,tip+.034*h)
                right=point(.86*length,4.8/n,tip+.034*h)
                end=point(length,0,tip)
                crown=point(0,0,top)
                mid=point(.61*length,0,.60*tip+.4*top)
                pine=rnd.choice([(.012,.077,.081),(.046,.138,.14),(.032,.09,.13)])
                color=rnd.choice([snow,ice,(.37,.57,.72)]) if rnd.random()>(.68 if festive else .24) else pine
                tri(left,end,mid,color);tri(mid,end,right,color)
                tri(mid,right,crown,color);tri(crown,left,mid,color)
                tri(left,right,end,night)
                for side in (-1,1):
                    for j in range(5 if festive else 2):
                        l=.58+j*.082
                        v=tip+h*(.92-l)*.32
                        tri(point(length*l,0,v),point(length*(l+.067),side*5/n,v+.016*h),point(length*(l+.16),side*6.4/n,v-.034*h),color)
                if festive:
                    if U(0,1)<.28:
                        ball(*point(length*1.013,0,tip+.016),U(.012,.029),rnd.choice([gold,flame,(7.,1.4,.15)]))
                    elif U(0,1)<.68:
                        ball(*point(length,.01,tip),U(.032,.068),rnd.choice([(.92,.074,.015),(.95,.47,.12),snow]))
        if festive:
            for i in range(562):
                u=i/562
                a=u*2*pi*9
                r=h*(.31*(1-u)**.81+.003)
                ball(x+r*cos(a),h*(.091+.906*u),z+r*sin(a),.018+U(0,.016),rnd.choice([gold,flame]))
            for i in range(10):
                a=i*pi/5;b=(i+1)*pi/5
                r=.306 if i%2==0 else .132
                s=.306 if i%2 else .132
                tri((x,h+.187,z+.1),(x+r*sin(a),h+.187+r*cos(a),z),(x+s*sin(b),h+.187+s*cos(b),z),flame if i%2 else gold)
    def house(x,z,w,h):
        d=w*1.25
        wall=rnd.choice([(.32,.107,.041),(.38,.256,.21),(.31,.084,.061),(.114,.18,.27)])
        box(x,0,z,w,h,d,wall)
        a=h+w*.58
        for s in (-1,1):
            t=z+s*d/2
            tri((x-w/2,h,t),(x+w/2,h,t),(x,a,t),wall)
            def roof(i,k,l):return (x+i*s*w*.611,a-i*w*.71+l,z+k*d*.596)
            face(roof(0,-1,.115),roof(0,1,.115),roof(1,1,.115),roof(1,-1,.115),snow)
            face(roof(1,-1,0),roof(1,1,0),roof(1,1,.115),roof(1,-1,.115),ice)
            face(roof(0,1,0),roof(0,1,.115),roof(1,1,.115),roof(1,1,0),snow)
            for j in range(13):
                ball(*roof(j/13,1.01,-.012),.021,gold)
                ball(*roof(1.004,2*j/13-1,-.01),.02,gold)
            for level in range(1+int(h>1.8)):
                y=.31+.94*level
                for xx in [x+s*w*.291]:
                    box(xx,y-.04,z+d*.503,.37,.54,.04,bark)
                    box(xx,y,z+d*.514,.301,.46,.033,flame)
                    box(xx,y,z+d*.53,.023,.47,.012,bark)
                    box(xx,y+.27,z+d*.53,.32,.034,.012,bark)
                for k in (-.31,0,.31):
                    bx=x+s*w*.503
                    box(bx,y,z+k*d,.045,.45,.28,gold)
                    box(bx,y+.22,z+k*d,.067,.028,.29,bark)
                    box(bx,y,z+k*d,.068,.47,.022,bark)
        for s in (-1,1):
            box(x+w*.464*s,0,z+d*.506,.064,h,.07,bark)
        if h>1.8:
            box(x,1.016,z+d*.506,w,.085,.09,bark)
        box(x,0,z+d*.52,.36,.83,.06,bark)
        box(x,h+.14,z+d*.52,.25,.26,.04,flame)
        box(x+w*.29,h,z,.239,w*.63,.25,bark)
        box(x+w*.29,h+w*.63,z,.285,.081,.29,snow)
    face((-35.,0,20.),(35.,0,20.),(35.,0,-39.),(-35.,0,-39.),snow)
    for k in range(3):
        for i in range(-6,7):
            if k==0 and abs(i)<1: continue
            house(i*3.1+U(-.34,.34),-3.3-k*3.9+U(-.62,.62),U(1.9,2.52),rnd.choice([1.37,2.22]))
    for s in (-1,1):
        for j in range(3):house(s*(4.4+.49*j),1.+j*3.86,2.34,1.58+.52*j)
        for j in range(6):tree(s*U(2.48,3.8),-1.+j*1.38,U(1.46,3.15))
        for j in range(4):
            x=s*(2.+.17*j);z=1.+j*2.35
            box(x,0,z,.056,1.32,.056,night);box(x,1.32,z,.149,.27,.15,flame)
            box(x,1.6,z,.248,.055,.25,snow)
            box(x,1.27,z,.238,.052,.23,night)
            for a in (-1,1): box(x+.078*a,1.32,z+.078,.02,.28,.02,night)
    for j in range(114):
        x=U(-23,23);z=U(-24,-12)
        tree(x,z,U(3.,9.))
    tree(0,0,5.48,True)
    p=ctx.program(vertex_shader=source('village.vert'),fragment_shader=source('village.frag'))
    vao=ctx.vertex_array(p,[(ctx.buffer(np.asarray(vertices,'f4')),'3f 3f','position','color')])
    res=2580
    tex=ctx.texture((res,res),4,dtype='f2')
    buf=ctx.framebuffer([tex],ctx.depth_renderbuffer(tex.size))
    def paint(g,u):
        old=ctx.fbo
        buf.use();buf.clear(0,0,0,0,depth=1)
        ctx.enable(gl.DEPTH_TEST)
        p['g'].value=g;p['u'].value=u
        vao.render()
        ctx.disable(gl.DEPTH_TEST)
        tex.build_mipmaps(0,7)
        old.use()
    return tex,paint
