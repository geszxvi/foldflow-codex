"""Indexed rounded perimeter with a machined lip and recessed inlay."""
import numpy as np,math
def mesh(ctx,name,source):
    plate=name=='kinetic_v1'
    # local xy extents, corner radius, height, surface material
    cross=([(0.001,.0005,.155,0),(.86,.14,.155,0),(.91,.17,.15,0),(.965,.205,.113,1),(1.,.24,.058,1),
            (1.,.24,-.05,2),(.976,.22,-.064,3),(.976,.22,-.091,3),(1.,.24,-.10,2),(1.,.24,-.16,2),(.935,.18,-.21,1),(.001,.0005,-.21,2)]
        if plate else [(.854,.057,-.054,2),(.854,.057,.032,2),(.864,.067,.05,1),(.873,.076,.05,3),
            (.877,.080,.045,2),(.893,.096,.045,0),(.896,.099,.049,1),(.962,.165,.049,0),
            (.968,.171,.049,3),(.977,.18,.049,2),(1.,.203,.031,1),(1.,.203,-.023,2),(.995,.198,-.029,3),
            (1.,.203,-.035,2),(1.,.203,-.052,2),(.988,.191,-.062,1),(.865,.068,-.062,2),(.854,.057,-.054,2)])
    count=5 if plate else 19
    def path(d,r,z,m):
        pts=[]
        for j in range(4):
            for i in range(count):
                theta=math.pi*.5*(j+i/(count-1))
                pts.append(((d-r)*(1 if j in (0,3) else -1)+r*math.cos(theta),
                           (d-r)*(1 if j<2 else -1)+r*math.sin(theta),z,m))
        return pts
    rows=[path(*a) for a in cross]
    points=[];indices=[]
    for j in range(1,len(rows)):
        k=len(points);n=len(rows[j])
        for a,b in zip(rows[j-1],rows[j]):points.extend([a[:3]+(b[3],),b])
        for i in range(n):
            h=k+2*i;m=k+2*((i+1)%n)
            indices.extend([h,m,h+1,h+1,m,m+1])
    prog=ctx.program(vertex_shader=source(name.split('_')[0]+'.vert'),fragment_shader=source('metal.frag'))
    vao=ctx.vertex_array(prog,[(ctx.buffer(np.array(points,'f4')),'4f','vert')],ctx.buffer(np.array(indices,'i4')))
    return prog,True,lambda:vao.render(instances=36*22 if plate else 60)
