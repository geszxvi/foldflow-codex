"""Full-bleed machined surfaces. All coordinates in cover half-height units."""
import numpy as np
from math import sin,cos,pi

def surface(ctx,name,source):
    cascade=name=='cascade_v1'
    mode='cascade' if cascade else 'domino'
    prog=ctx.program(vertex_shader=source(mode+'.vert'),fragment_shader=source(mode+'.frag'))
    if cascade:
        # Rounded crest, chamfer, inlaid thread, undercut. Tessellate along every rib.
        section=[(-.500,-.68),(-.463,-.60),(-.443,.035),(-.419,.103),(-.368,.131),
                 (-.305,.131),(-.265,.087),(-.238,.08),(-.15,.077),(.15,.048),
                 (.32,.018),(.398,-.006),(.432,-.05),(.448,-.112),(.456,-.60),(.50,-.68)]
        vertices=np.array([(u,i/128.-1.75,z) for i in range(449) for u,z in section],'f4')
        n=len(section)
        cells=np.arange(n*448,dtype='i4').reshape(448,n)[:,:-1].reshape(-1,1)
        faces=cells+np.array([[0,1,n,n,n+1,1]],'i4')
        instances=59
    else:
        # Thin rounded rectangular blocks with chamfered caps and two gold faces.
        cross=[(.001,.001,.263),(.805,.029,.263),(.905,.095,.259),(.966,.161,.236),
               (.997,.192,.196),(1.,.195,.132),(1.,.195,-.32),(.965,.16,-.37),
               (.905,.10,-.395),(.001,.001,-.395)]
        def path(d,r,z):
            pts=[]
            for j in range(4):
                for i in range(6):
                    a=.5*pi*(j+i/5.)
                    pts.append(((d-r)*(1 if j in (0,3) else -1)+r*cos(a),
                        ((d-r)*2.12 if d<.01 else 2.12-.195)*(1 if j<2 else -1)+r*sin(a),z))
            return pts
        vertices=np.array([p for row in cross for p in path(*row)],'f4')
        n=24
        a=np.arange(n*(len(cross)-1),dtype='i4')
        b=a//n*n+(a+1)%n
        faces=np.stack([a,b,a+n,a+n,b,b+n],axis=1)
        instances=33*21
    vao=ctx.vertex_array(prog,[(ctx.buffer(vertices),'3f','pos')],ctx.buffer(faces.astype('i4')))
    return prog,True,lambda:vao.render(instances=instances)
