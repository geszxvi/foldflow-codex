import numpy as np
from math import sin,cos,pi
def fractures(ctx,prog):
    rng=np.random.default_rng(85531)
    cells=[]
    def radial(r,a):return np.array([cos(a)*r,sin(a)*r])
    ring=[(0.,0.)]
    count=17
    angles=(np.arange(count)+rng.uniform(-.31,.31,count))*2*pi/count
    # Radial brittle fracture, consistently subdividing shared boundaries.
    for j,d in enumerate((.116,.267,.53,.88,1.44,2.1)):
        curr=[]
        for i in range(count):
            angle=angles[i]+rng.uniform(-.036,.036)+.085*sin(i*1.3)*j*.23
            p=radial(d*rng.uniform(.72,1.16),angle)
            curr.append(tuple(p))
        for i in range(count):
            a=ring[i%len(ring)];b=curr[i];c=curr[i-1];e=ring[i-1] if j else a
            if j==0: cells.append((a,b,c))
            elif rng.uniform()<.61:
                if rng.uniform()<.5:cells.extend([(a,b,c),(c,e,a)])
                else:cells.extend([(a,b,e),(e,b,c)])
            else:cells.append((a,b,c,e))
        ring=curr
    edges={}
    def rough(v,w,rank):
        if rank==0:return [v]
        x,y=w-v;mid=(v+w)*.5+np.array([-y,x])*rng.uniform(-.12,.12)
        return rough(v,mid,rank-1)+rough(mid,w,rank-1)
    def edge(p,q):
        if (p,q) not in edges:
            v,w=np.array(p),np.array(q)
            a=rough(v,w,4)+[w]
            edges[p,q]=a
            edges[q,p]=a[::-1]
        return edges[p,q][:-1]
    result=[]
    def plate(pts,uid,free):
        center=np.mean(pts,axis=0)
        thick=rng.uniform(.028,.081) if not free else rng.uniform(.002,.016)
        prop=[*center,thick,*rng.random(3),free]
        def vx(v,z,h,f,k):
            result.append([*v,z,h,f,*k,*prop])
        o=(0.,0.)
        for i,v in enumerate(pts):
            w=pts[i-1]
            dr=v-w
            n=np.array([-dr[1],dr[0]])/np.linalg.norm(dr)
            dist=abs(np.dot(v-center,n))
            for z in [0.,thick]:
                vx(center,z,dist,0.,o);vx(w,z,0.,0.,o);vx(v,z,0.,0.,o)
            for x,z in [(v,0.),(w,0.),(w,thick),(w,thick),(v,thick),(v,0.)]:
                vx(x,z,0.,1.,n)
    for i,cell in enumerate(cells):
        pts=sum((edge(cell[k-1],p) for k,p in enumerate(cell)),[])
        plate(pts,i,0.)
    for i in range(340):
        p=radial(rng.uniform(.004,.43),rng.uniform(0.,6.29))
        dim=.0014+rng.random()**3*.028
        pts=[p+radial(dim*rng.uniform(.41,1.25),j*pi*2./3.+rng.random()) for j in range(3)]
        plate(pts,i,1.)
    return ctx.vertex_array(prog,[(ctx.buffer(np.asarray(result,'f4').tobytes()),'3f 2f 2f 3f 4f','P','rim','norm','center','param')])
