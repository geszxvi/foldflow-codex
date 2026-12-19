from noel2 import alpine as A
from noel2.alpine import cube as box,quad,tri,orb,faces,spheres,column
from math import *
import numpy as np, random
R=random.Random(274);U=R.uniform
def cyl(x,y,z,r,d,m,axis=0,n=28):
    def pt(i,end):
        a,b,c=d*end,r*sin(i*tau/n),r*cos(i*tau/n)
        return (x+a,y+b,z+c) if not axis else (x+c,y+b,z+a)
    for i in range(n):
        a,b,c,e=pt(i,0),pt(i+1,0),pt(i+1,1),pt(i,1)
        quad(a,b,c,e,m)
        tri((x,y,z),a,b,m);tri(pt(0,1),c,e,m)
def steam():
    # x is distance aft of the front lamp.
    box(4.87,.91,0,10.54,.48,2.38,21)
    box(5,1.31,0,9.94,.17,2.76,20)
    box(5,1.48,0,9.8,.047,2.76,22)
    cyl(.32,2.46,0,1.064,7.77,20,0,52)
    for i in range(9):cyl(.36+i*.86,2.46,0,1.085,.06,22 if i%2==0 else 20,0,48)
    for j in range(3):cyl(.31-.13*j,2.46,0,1.101-.083*j,.13,20 if j!=1 else 22,0,48)
    for j in range(26):
        a=j*tau/26;orb(.037,2.46+.842*sin(a),.842*cos(a),.039,22)
    cyl(-.065,2.46,0,.33,.13,22)
    cyl(-.10,2.46,0,.273,.08,21)
    for h in range(6):
        a=h*tau/6
        tri((-.121,2.46,0),(-.121,2.46+.25*sin(a),.25*cos(a)),(-.121,2.46+.103*sin(a+.68),.103*cos(a+.68)),22)
    for h,r,r2,d,m in [(3.38,.49,.33,.29,20),(3.67,.33,.44,.53,20),(4.2,.44,.515,.126,22),(4.326,.514,.52,.094,20)]:
        column(1.37,h,0,r,d,r2,m,32)
    for x in [3.48,5.61]:
        column(x,3.38,0,.41,.53,.352,22,18)
        orb(x,3.91,0,.351,22,.55)
    box(8.63,1.41,0,2.8,2.75,2.72,21)
    box(8.63,4.14,0,3.2,.23,3.06,20)
    box(8.63,4.37,0,3.28,.074,3.10,0)
    for s in (-1,1):
        for j in range(64):
            orb(.55+j*.118,2.1,s*1.065,.024,22)
        for j in range(8):
            box(j*.92+.76,1.52,s*1.28,.036,.114,.044,22)
        cyl(.2,1.84,s*1.23,.037,6.85,22)
        for j in range(9):box(.32+j*.82,1.41,s*1.23,.045,.45,.05,20)
    for i in range(5):
        x=15.15+10.06*i
        box(x,.88,0,9.62,.45,2.49,20)
        box(x,1.33,0,9.62,2.57,2.68,21)
        box(x,3.90,0,9.84,.22,2.91,20)
        box(x,4.12,0,9.84,.107,2.91,0)
        box(x,1.58,0,9.9,.058,2.8,22)
        box(x,3.63,0,9.9,.064,2.8,22)
        for j in range(9):
            b=x+1.01*(j-4)
            box(b,2.04,0,.862,1.27,2.703,22);box(b,2.1,0,.78,1.15,2.72,24)
            box(b,2.1,0,.042,1.16,2.737,20);box(b,2.96,0,.791,.048,2.737,20)
        for k in (-3.65,-2.31,2.31,3.65):cyl(x+k,.68,-1.15,.512,2.3,20,1,16)
    for s in [-1,1]:
        for h in [1.71,2.9]:
            cyl(.39,h,1.03*s,.051,7.13,22)
            for i in range(7):box(.56+i,h-.069,1.041*s,.091,.15,.13,20)
        box(8.63,2.51,1.369*s,1.91,1.28,.04,24)
        for j in range(3):box(7.7+.93*j,2.5,1.4*s,.085,1.37,.06,22)
        for z in [.74,1.21]:box(7.21,2.64,z*s,.362,1.06,.35,24)
        for j in range(39):orb(.16+j*.252,1.38,s*1.39,.035,10)
        for k in range(5):
            box(-.41+k*.132,.22+k*.128,.59*s,1.04,.126,1.33,21 if k%2 else 20)
        for x in [1.24,2.48,4.21,6.01,7.8,9.37]:
            for r,off,mat in [(.679,1.04,20),(.622,1.16,22),(.578,1.186,20),(.158,1.212,22)]:
                cyl(x,.831,s*off,r,.06*s,mat,1)
            for i in range(13):
                a=tau*i/13
                tri((x,.83,s*1.216),(x+.581*cos(a),.83+.58*sin(a),s*1.216),(x+.581*cos(a+.14),.83+.58*sin(a+.14),s*1.216),28)
        box(5.1,.65,1.28*s,7.4,.136,.092,22)
        cyl(-.48,1.03,.984*s,.147,.38,20)
        cyl(-.52,1.03,.984*s,.104,.05,23)
    cyl(-.314,3.51,0,.38,.674,20)
    cyl(-.35,3.51,0,.322,.111,22)
    cyl(-.37,3.51,0,.284,.03,23)
def bridge():
    for k in range(-4,6):
        x=16*k
        for j in range(28):
            def arc(i,z):
                a=i*pi/28
                return x+6.6*cos(a),-9+6.6*sin(a),z
            l,r=arc(j,2.06),arc(j+1,2.06)
            quad(l,r,(r[0],-.38,r[2]),(l[0],-.38,l[2]),25)
            quad(l,r,arc(j+1,-2.06),arc(j,-2.06),26)
            quad(l,r,(r[0],r[1]+.58,2.096),(l[0],l[1]+.58,2.096),27)
        box(x+8,-34,0,2.8,33.65,4.12,25)
        box(x+8,-9.41,0,3.18,.44,4.52,27)
    box(0,-.637,0,140,.621,4.6,27)
    box(0,-.215,0,140,.216,4.83,0)

    for s in [-1,1]:
        box(0,.01,s,145,.155,.132,20)
        for j in range(-61,65):
            box(j,0,s*2.15,.049,.79,.063,20)
            orb(j,.804,s*2.15,.045,10)
        for h in [.33,.76]:box(0,h,2.15*s,140,.057,.046,20)
    for j in range(-96,130):box(j*.548,-.018,0,.19,.076,2.94,1)
def forest():
    # one branched conifer for instancing
    out=[]
    def face(a,b,c,k):out.extend([(*v,k) for v in [a,b,c]])
    for i in range(19):
        h=.087+.048*i
        for j in range(9):
            a=tau*j/9+i*2.39+U(-.17,.17)
            r=(1.-h)**.79*U(.124,.244)
            def p(f,l,y):return r*(f*cos(a)-l*sin(a)),h+y*r,r*(f*sin(a)+l*cos(a))
            for k in range(7):
                f=.085+.12*k
                w=U(.108,.214)*(1.-f*.42)
                s=(-1)**k
                reach=U(.185,.326)*(1.-.6*f)
                drop=-.32*f+.17*(1.-f)**2
                t=p(f-.13,0,drop+.18)
                tip=p(f+.29,reach*s,drop-U(.02,.18))
                y=p(f+.14,reach*s*.83,drop+.047)
                for side in (-1,1):
                    v=p(f+.2,reach*s*.81+side*w,drop-.05)
                    face(t,y,v,30);face(tip,y,v,30)
                    face(tip,v,p(f+.24,reach*s*.88+side*w*.58,drop-U(.12,.278)),31)
    return np.array(out,'f4')
def hills(x,z,express):
    if express:return -25.+.003*(x*x*.6+(z+12)**2)+1.62*sin(x*.13+z*.08)
    return .004+.055*sin(x*2+z)+.062*cos(z*2.4)+max(0.,hypot(x,z)-9.)**1.32*.046
def build(express):
    for seq in (A.faces,A.spheres,A.twigs,A.sprigs):seq.clear()
    A.rng.seed(137)
    R.seed(274)
    trees=[]
    if express:
        steam(); car=(faces[:],spheres[:]);faces.clear();spheres.clear()
        bridge()
        for i in range(87):
            x,z=U(-46,71),U(-67,-11)
            y=hills(x,z,True)
            w=U(2.4,6.4);h=U(2.1,4.1)
            box(x,y-.8,z,w,h+.94,w,1)
            box(x+w*.28,y+h,z,w*.093,w*.57,w*.112,2)
            for i in range(9): orb(x+w*(i*.124-.5),y+h+.057,z+w*.59,.084,10)
            for s in (-1,1):
                def pt(m,b):return x+m*w*.6*s,y+h+(1-m)*.57*w,z+w*.6*b
                quad(pt(0,1),pt(1,1),pt(1,-1),pt(0,-1),0)
                tri(pt(0,1),pt(1,1),(x,y+h,z+w*.6),2)
                for j in range(3):
                    box(x+(j-1)*w*.29,y+.57,z,.47,1.14,w+.1,24)
                    box(x,y+.61,z+(j-1)*w*.29,w+.1,1.,.51,24)
    else:
        car=None
        A.pine(0,0,6.22,True)
        for x,y,z,x1,y1,z1,w,_ in A.sprigs[::3]:
            if y1>1 and U(0,1)<.47:
                for k in range(4):
                    orb(x1+U(-.46,.46)*w,y1+w*U(.43,.75),z1+U(-.46,.46)*w,w*U(.43,.73),0,U(.36,.69),1.04)
        A.chalet(4.25,-2.62,4.2,3.11,1)
        A.chalet(-6.3,-7.2,3.4,2.7,1)
        for j in range(3):
            A.lamp(2.01+j*1.95,1.5+j*2.51)
            A.lamp(-2.23-j*1.95,1.4+j*2.67)
        for i in range(5):
            x=4.2+.22*sin(i)
            box(x,i*.061,-1.2-.216*i,2.3,.104,.275,1)
        for x,z in [(2.01,1.5),(-2.23,1.4),(3.96,4.),(-4.18,4.)]:
            orb(x,-.067,z,.62,0,.42)
        for i in range(-9,9):
            x=i*.49
            for z in [2.67,4.11,5.83]:
                if abs(x)>.86*z:orb(x+U(-.07,.07),.016,z+U(-.16,.16),U(.31,.67),0,.41)
    for j in range(1580 if express else 580):
        x,z=U(-83,122) if express else U(-40,40),U(-92,28) if express else U(-43,8)
        if express:
            if abs(z)<5 or (z>0 and abs(x)<32):continue
        elif (z>-9 and abs(x)<7.6) or z>0 and abs(x)<10.:continue
        trees.append((x,hills(x,z,express)-.31,z,U(3.,11.) if express else U(2.3,8.9)))
    if not express:
        for x,z,h in [(-3.,-4.,5.3),(-4.4,-3.3,3.4),(-4.35,.2,6.8),(7.,-2.,7.2),(7.7,.45,4.75),(5.9,3.7,2.1),(-4.8,5.4,3.3)]:
            trees.append((x,-.21,z,h))
    for j in range(-47,51):
        for k in range(-49,31):
            d=2.3 if express else 1.0
            def pt(f,g):
                x,z=(j+f)*d,(k+g)*d
                return x,hills(x,z,express),z
            quad(pt(0,0),pt(1,0),pt(1,1),pt(0,1),15)
    return car,trees
