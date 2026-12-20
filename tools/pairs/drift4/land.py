from fir import plants,spruce
import numpy as np

from math import *
from pathlib import Path
root=Path(__file__).parent
def grid(x,y,z,kind,light):
    dz,dx=np.gradient(z)
    sy=np.gradient(y,axis=0)
    sx=np.gradient(x,axis=1)
    normal=np.stack([-dx/sx,-dz/sy,np.ones_like(x)],2)
    normal/=np.linalg.norm(normal,axis=2,keepdims=True)
    data=np.dstack((x,y,z,normal,np.full_like(x,kind),light)).astype('f4')
    h,w=z.shape
    ids=np.arange(w*h,dtype=np.int32).reshape(h,w)[:-1,:-1].ravel()
    idx=ids[:,None]+np.array([0,1,w,w,1,w+1],np.int32)
    return data,idx
def noise(x,y):
    # reproducible value noise in world space
    i,j=np.floor(x).astype('i4'),np.floor(y).astype('i4')
    u,v=x-i,y-j
    u=u*u*(3-2*u)
    v=v*v*(3-2*v)
    def h(a,b):return field[a%512,b%512]
    return (h(i,j)*(1-u)+h(i+1,j)*u)*(1-v)+(h(i,j+1)*(1-u)+h(i+1,j+1)*u)*v
field=np.random.default_rng(921).uniform(-1,1,(512,512)).astype('f4')
def ridges(x,y,oct):
    h=0.
    acc=1.
    for i in range(oct):
        n=noise(x,y)
        h+=acc*(.45-abs(n))
        acc*=.51
        x,y=1.61*x+1.246*y+14.2,1.61*y-1.246*x+27.1
    return h
def sun(x,y,z):
    illumination=np.ones_like(z)
    step=x[0,1]-x[0,0]
    for i in (2,4,7,10,15,23,35,50,73,102,150,210):
        extent=round(i*.446)
        gap=z[i:,extent:]+step*i*.326-z[:-i,:-extent]
        illumination[i:,extent:]=np.minimum(illumination[i:,extent:],np.clip(.42+gap*4/(step*i),0.,1.))
    return illumination
def edges():
    x,y=np.meshgrid(np.linspace(-83,83,820,dtype='f4'),np.linspace(-127,92,1024,dtype='f4'))
    margin=np.abs(x-np.minimum(14,.0052*np.maximum(0,-y-7)**2))-9.8+noise(x*.14,y*.21)*.77
    a=np.clip(margin*.48,0.,1.)
    z=-.21+a*(1.14+.44*noise(.51*x,.44*y)+.2*noise(.31*x,1.31*y))
    z+=np.maximum(0.,margin-1.8)*(.062+.037*noise(x*.15,y*.095))
    z+=.168*a*ridges(.9*x,.93*y,4)
    z+=np.maximum(0,np.abs(y+19)-57)**1.16*.020
    return grid(x,y,z,2,sun(x,y,z))
def builds(ctx,shader):
    calls=[]
    def add(data,idx=None,locations=None):
        inst=np.asarray(locations if locations else [[0,0,0,1,1,0]],'f4')
        b=ctx.buffer(data.tobytes())
        buf=ctx.buffer(inst.tobytes())
        vao=ctx.vertex_array(shader,[(b,'3f 3f 2f','xyz','normal','material'),(buf,'4f 2f /i','place','rotateBy')],index_buffer=ctx.buffer(idx.tobytes()) if idx is not None else None)
        calls.append((vao,len(inst)))
    add(*edges())
    for k in range(5):
        for lod in range(2):
            locs=[]
            for x,y,z,h,r,i in plants():
                if i!=k or int(abs(x)+abs(y+20)>48)!=lod:continue
                locs.append([x,y,z-.65,h,cos(r),sin(r)])
            xyz,snow=spruce(k,lod)
            normals=np.cross(xyz[:,1]-xyz[:,0],xyz[:,2]-xyz[:,0])
            normals/=np.maximum(1e-10,np.linalg.norm(normals,axis=1,keepdims=True))
            material=np.stack([snow*0+4,snow],1)
            data=np.column_stack([xyz.reshape(-1,3),normals.repeat(3,0),material.repeat(3,0)])
            add(data.astype('f4'),None,locs)
    # Isolated outcrops and talus. Vary bedding and the extent of the snow cap.
    g=np.random.default_rng(216)
    for k in range(5):
        u,v=np.meshgrid(np.linspace(-pi,pi,57),np.linspace(-pi*.5,pi*.5,28))
        x,y,z=np.cos(u)*np.cos(v),np.sin(u)*np.cos(v),np.sin(v)
        r=(1.+.27*ridges(1.48*x+.88*z+k,1.56*y+z,4))
        p=np.stack([x*r*.98,y*r*.73,np.clip(z*r,-1.,.876)*g.uniform(.56,1.)],axis=2)
        p[:,:,0]+=p[:,:,2]*g.uniform(-.37,.37)
        q=np.cross(np.gradient(p,axis=1),np.gradient(p,axis=0))
        q/=np.maximum(1e-8,np.linalg.norm(q,axis=2,keepdims=True))
        data=np.dstack([p,q,np.full_like(x,5.),np.maximum(.3,.96*x*x)]).astype('f4')
        j=np.arange(x.size,dtype=np.int32).reshape(x.shape)[:-1,:-1].ravel()
        idx=j[:,None]+np.array([0,1,57,57,1,58],np.int32)
        positions=[]
        for i in range(23):
            X=g.choice([-1,1])*g.uniform(14.,31.)
            Y=g.uniform(-85.,64.)
            X+=min(14,.0052*max(0,-Y-7)**2)
            h=g.uniform(.4,2.7)*min(1.,abs(X)/17)
            a=g.uniform(-pi,pi)
            positions.append([X,Y,.38+.055*(abs(X)-11),h,cos(a),sin(a)])
        add(data,idx,positions)

    # Winter road stakes at alternating distances down both verges.
    for side in (-1,1):
        poles=[]
        for i in range(-6,6):
            y=i*13.8-2.4+side*2.15
            x=side*9.05+min(14,.0052*max(0,-y-7)**2)
            poles.append([x,y,0,1,1,0])
        verts=[]
        for j in range(12):
            for k,t in [(0,0),(1,0),(1,1),(1,1),(0,1),(0,0)]:
                a=(j+k)*pi/6
                verts.append([.037*cos(a),.037*sin(a),1.69*t,cos(a),sin(a),0,3.,1.])
        add(np.array(verts,'f4'),locations=poles)
    return calls
