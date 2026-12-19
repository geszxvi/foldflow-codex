import numpy as np,moderngl as gl
from math import sin,cos,pi
from noel2.canopy import create
def atelier(ctx,source):
    rows=[]
    A=np.asarray
    def unit(v):return v/np.maximum(np.linalg.norm(v,axis=-1,keepdims=True),1e-8)
    def grid(p,n,part,kind=0):
        indices=np.arange(len(p)*len(p[0])).reshape(p.shape[:2])
        b=indices[:-1,:].reshape(-1);c=np.roll(indices[:-1,:],-1,axis=1).reshape(-1)
        ix=(np.array((b,c,b,b,c,c)).T+np.array((0,0,1,1,0,1))*len(p[0])).reshape(-1)
        rec=np.zeros((p.size//3,15),'f4')
        rec[:,:3]=p.reshape(-1,3)
        rec[:,3:6]=n.reshape(-1,3)
        rec[:,9:]=[1,1,1,0,kind,part]
        rows.append(rec[ix])
    def tube(path,w,part=0,N=8,kind=0):
        p=A(path)
        v=unit(np.gradient(p,axis=0))
        bs=unit(np.cross(v,[0,0,1] if abs(v[0,2])<.9 else [1,0,0]))
        bt=np.cross(v,bs)
        a=np.arange(N)[None,:,None]*2*pi/N
        n=bs[:,None,:]*np.cos(a)+bt[:,None,:]*np.sin(a)
        grid(p[:,None,:]+w*n,n,part,kind)
    def bead(p,r,part=0,kind=0):
        a=np.linspace(0,pi,9)[:,None];b=np.arange(12)[None,:]*pi/6
        n=np.stack((np.sin(a)*np.cos(b),np.sin(a)*np.sin(b),np.cos(a)+b*0),axis=-1)
        grid(p+n*r,n,part,kind)
    def ring(r,z,w,part=0):
        tube([(r*cos(a),r*sin(a),z) for a in np.linspace(0,2*pi,101)],w,part,12)
    # Construct a convex brilliant and record the actual plane equations for internal rays.
    angles=np.arange(8)*pi/4
    def layer(rad,z,offset=0):
        return np.stack((rad*np.cos(angles+offset),rad*np.sin(angles+offset),z+angles*0),axis=-1)
    stone=np.vstack(([0,0,-.96],layer(.73,-.41,pi/8),layer(1,0),layer(.87,.175,pi/8),layer(.55,.35)))
    from itertools import combinations
    tri=A(list(combinations(range(len(stone)),3)))
    v=stone[tri]
    ns=unit(np.cross(v[:,1]-v[:,0],v[:,2]-v[:,0]))
    h=(ns*v[:,0]).sum(1)
    ns*=np.sign(h)[:,None];h=abs(h)
    keep=((ns@stone.T-h[:,None]).max(1)<1e-6)&(h>.0001)
    top=(ns[:,2]>.9999)
    tri=np.vstack((tri[keep&~top],[[25,j,j+1] for j in range(26,32)]))
    normals=np.vstack((ns[keep&~top],[[0,0,1]]*6))
    planes=np.unique(np.round(np.column_stack((normals,(normals*stone[tri[:,0]]).sum(1))),6),axis=0)
    def jewel(p,s,a=0,kind=1,part=0):
        tr=A([[cos(a),sin(a),0],[-sin(a),cos(a),0],[0,0,1]])
        rec=np.empty((tri.size,15),'f4')
        rec[:,6:9]=stone[tri.flatten()]
        rec[:,:3]=p+(rec[:,6:9]*s)@tr
        rec[:,3:6]=np.repeat(normals,3,axis=0)
        rec[:,9:12]=s
        rec[:,12:]=[a,kind,part]
        rows.append(rec)
    for k in range(8):
        a=k*pi/4
        def at(x,y,z,b=a):return A([x*cos(b)-y*sin(b),y*cos(b)+x*sin(b),z])
        L=[.845,.701,1.04,.701][k%4]
        # Gold openwork arches carry individually mounted crystal navettes.
        jewel(at(.42*L+.094,0,.026),(.381*L,.108,.174),a,1)
        for side in (-1,1):
            def C(t):return at(.141+(L-.141)*t,side*(.10*(1-t)+.099*sin(pi*t)*(1.12-.69*t)),.016+.014*sin(pi*t))
            tube([C(t) for t in np.linspace(0,1,48)],.010)
            for x in np.linspace(.035,.9,23):
                bead(C(x)+[0,0,.009],.006)
            tube([at(.22+t*(L-.22),side*(.094*(1-t)+.018*sin(pi*t)),.025+.08*(1-t)) for t in np.linspace(0,1,20)],.0053)
            for t in (.15,.58):
                foot=at(.25+.49*t*L,side*(.095-.016*t),.062)
                bead(foot,.015)
                tube([C((.25+.49*t*L-.141)/(L-.141)),foot],.008)
                tube([foot,at(.25+.49*t*L,side*(.095-.016*t),-.039)],.006)
        bead(at(L,0,.016),.016)
        jewel(at(.87*L,0,.039),(.086*L,.034,.057),a,2 if k%2 else 1)
        # Second, rotating layer of rays.
        b=a+pi/8
        jewel(at(.396,0,-.053,b),(.202,.063,.122),b,1,1)
        for side in (-1,1):
            tube([at(.156+.531*t,side*(.042*(1-t)+.067*sin(pi*t)),-.045,b) for t in np.linspace(0,1,25)],.009,1)
            tube([at(.224+.229*t,side*(.071+.05*sin(pi*t)),-.033,b) for t in np.linspace(0,1,24)],.006,1)
            for t in (.43,.51):
                bead(at(.406+t*.27,side*.057,-.028,b),.012,1)
        bead(at(.686,0,-.042,b),.023,1)
        jewel(at(.634,0,-.032,b),(.041,.032,.04),b,2,1)
    for i in range(24):
        a=i*pi/12
        jewel(at(.206,0,.14,a),(.027,.025,.054),a,1)
        bead(at(.205,0,.139,a+.065),.009)
        if i%3==0:bead(at(.159,0,.183,a),.014)
    for r,z,w in [(.165,.156,.013),(.24,.119,.012),(.235,.146,.006),(.182,.138,.006),(.177,.065,.016)]:ring(r,z,w)
    jewel([0,0,.165],(.161,.161,.188),0,2)
    for i in range(2):
        tube([(cos(t)*.05*(1-i),-1.09-.062*sin(t),.016+i*.039*cos(t)) for t in np.linspace(0,2*pi,61)],.008)
    for side in (-1,1):
        tube([(side*.004,-1.15,.016),(side*.025,-4.,.016)],.003)
    prog=ctx.program(vertex_shader=source('jewel.vert'),fragment_shader=source('jewel.frag').replace('PLANECOUNT',str(len(planes))))
    prog['facets'].write(planes.astype('f4').tobytes())
    vao=ctx.vertex_array(prog,[(ctx.buffer(np.concatenate(rows).tobytes()),'3f 3f 3f 3f 3f','position','normal','local','dims','meta')])
    return prog,vao,create(ctx)
