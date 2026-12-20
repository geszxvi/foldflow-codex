"""Snow loaded fir branches. World coordinates in metres."""
import numpy as np
from math import *
def plants():
    g=np.random.default_rng(8143)
    # Leave an opening looking down the pass and another for the setting sun.
    for i in range(520):
        y=g.uniform(-110,81)
        side=g.choice([-1,1])
        x=side*g.uniform(13.,67.)+min(14,.0052*max(0,-y-7)**2)
        if abs(x)<15.2 and side==1 and y>-56:continue
        if y<-48 and abs(x-7-.45*(y+30))<10:continue
        z=.45+.075*max(0.,abs(x)-19)
        h=g.uniform(5.5,16.)*(.76+.24*min(1.,abs(x-3)/26))
        yield x,y,z,h,g.uniform(0,tau),i%5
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
    fullness=rand(.121,.189)
    for j in range(31 if not lod else 20):
        v=.112+.884*j/(30 if not lod else 19)
        a=rand(0,tau)
        for k in range(8 if not lod else 6):
            a+=rand(.53,1.06)
            l=(1.03-v)**.70*fullness*rand(.55,1.23)
            z=v+rand(-.024,.018)
            tip=-l*rand(.02,.61)+.014
            w=.164*l+.002
            cluster(0,0,z,a,l,w,w*.69,tip,rand(.21,.64))
            for s in (-1,1):
                for t in ((.14,.24,.34,.45,.55,.65,.76,.85,.9) if not lod else (.23,.48,.76)):
                    u=t+rand(-.07,.08)
                    d=rand(.14,.43)*l*(1.56-u)
                    cluster(l*u*cos(a),l*u*sin(a),z+tip*u,a+s*rand(.46,1.18),d,d*.21,d*.395,-d*rand(-.04,1.52),rand(.19,.89))
    coords=np.array([p[:3] for p in parts],'f4')
    color=np.array([p[3] for p in parts],'f4')
    return coords,color
