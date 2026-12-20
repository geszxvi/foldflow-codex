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
    margin=np.abs(x-1.6*np.sin(.12*y))-10.5+noise(x*.14,y*.21)*.77
    a=np.clip(margin*.48,0.,1.)
    z=-.21+a*(1.12+.30*noise(.51*x,.44*y)+.2*noise(.31*x,1.31*y))
    z+=np.maximum(0.,margin-1.8)*(.026+.017*noise(x*.15,y*.095))
    z+=.168*a*ridges(.9*x,.93*y,4)
    z+=np.maximum(0,np.abs(y+19)-54)**1.16*.006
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
    # Winter road stakes at alternating distances down both verges.
    for side in (-1,1):
        poles=[]
        for i in range(-6,6):
            y=i*13.8-2.4+side*2.15
            x=side*9.39+1.6*sin(.12*y)
            poles.append([x,y,0,1,1,0])
        verts=[]
        for j in range(12):
            for k,t in [(0,0),(1,0),(1,1),(1,1),(0,1),(0,0)]:
                a=(j+k)*pi/6
                verts.append([.037*cos(a),.037*sin(a),1.69*t,cos(a),sin(a),0,3.,1.])
        add(np.array(verts,'f4'),locations=poles)
    return calls
