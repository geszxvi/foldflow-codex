"""Snow loaded fir branches. World coordinates in metres."""
import numpy as np
from math import *
def plants():
    g=np.random.default_rng(128)
    for i in range(1120):
        side=g.choice([-1,1])
        y=g.uniform(-130,87)
        x=side*g.uniform(10.2,76.)
        if abs(x)<15.8 and -45<y<10:continue
        if abs(y+17)>62 and i%2==1:x*=.32
        z=.45+.075*(abs(x)-11)+1.2*sin(x*.21)*sin(y*.17)
        yield float(x),float(y),max(.15,z)-.48,g.uniform(4.7,13.3),g.uniform(0,tau),i%4
def spruce(seed,lod=0):
    g=np.random.default_rng(seed+125)
    rand=g.uniform
    parts=[]
    def cluster(x,y,z,angle,l,w,h,tip,col):
        # irregular bough, with a folded saddle of snow along the spine
        c,s=cos(angle),sin(angle)
        def p(t,b,d):
            return (x+t*l*c-b*w*s,y+t*l*s+b*w*c,z+tip*t+d*h)
        A,B,C,D,E,F=p(0,0,0),p(.28,-1,-.38),p(.42,0,.62),p(.41,1,-.51),p(1,0,-.16),p(.49,0,-1.)
        parts.extend([(A,B,C,col),(A,C,D,col),(B,E,C,col),(C,E,D,col),
                      (A,F,B,0),(A,D,F,0),(F,E,B,0),(D,E,F,0)])
    for i in range(6):
        a,b=i*tau/6,(i+1)*tau/6
        A,B=(.014*cos(a),.014*sin(a),-.08),(.014*cos(b),.014*sin(b),-.08)
        parts.append((A,B,(0,0,1.005),-.2))
    fullness=rand(.14,.223)
    for j in range(31 if not lod else 20):
        v=.112+.884*j/(30 if not lod else 19)
        a=rand(0,tau)
        for k in range(8 if not lod else 6):
            a+=rand(.53,1.06)
            l=(1.03-v)**.70*fullness*rand(.55,1.23)
            z=v+rand(-.024,.018)
            tip=-l*rand(.11,.64)+.014
            w=.164*l+.002
            cluster(0,0,z,a,l,w,w*.69,tip,rand(.29,.83))
            for s in (-1,1):
                for t in ((.14,.24,.34,.45,.55,.65,.76,.85,.9) if not lod else (.33,.66)):
                    u=t+rand(-.07,.08)
                    d=rand(.14,.43)*l*(1.56-u)
                    cluster(l*u*cos(a),l*u*sin(a),z+tip*u,a+s*rand(.46,1.18),d,d*.16,d*.44,-d*rand(-.10,.86),rand(.12,1.04))
    coords=np.array([p[:3] for p in parts],'f4')
    color=np.array([p[3] for p in parts],'f4')
    return coords,color
