import sys, bpy as b, numpy as np
from pathlib import Path
root6=Path(__file__).resolve().parent
sys.path.insert(0,str(root6))
from land import ridges,noise
def export(objects,name):
    b.ops.object.select_all(action='DESELECT')
    for o in objects:o.select_set(True)
    b.context.view_layer.objects.active=objects[0]
    if len(objects)>1:b.ops.object.join()
    o=objects[0]
    o.name=name
    b.ops.object.material_slot_remove_unused()
    b.ops.export_scene.fbx(filepath=str(root6/(name+'.fbx')),use_selection=True,object_types={'MESH'},use_mesh_modifiers=False,mesh_smooth_type='OFF',bake_anim=False,axis_forward='-Y',axis_up='Z',apply_unit_scale=True,apply_scale_options='FBX_SCALE_ALL',add_leaf_bones=False)

def newmesh(name,v,f,keys,index):
    mesh=b.data.meshes.new(name)
    mesh.from_pydata(v.tolist(),[],f.tolist())
    for k in keys:mesh.materials.append(b.data.materials.new('FF'+k))
    mesh.polygons.foreach_set('material_index',np.array(index,'i4').ravel())
    mesh.update()
    o=b.data.objects.new(name,mesh)
    b.context.collection.objects.link(o)
    export([o],name)

from math import *
for seed in range(4):
    rng=np.random.default_rng(7979+seed)
    r=rng.uniform
    pts,faces,classes=[],[],[]
    def branch(origin,ang,span,width,bend,droop,snow):
        c,s=cos(ang),sin(ang)
        x,y,z=origin
        base=len(pts)
        # Snow sits on top of bundles of needles. Broken lower edge and upturned ends.
        for j,t in enumerate((0,.24,.55,.81,1.)):
            w=[.38,1.,.89,.57,.047][j]*width*r(.76,1.19)
            u=t*span
            v=sin(t*pi)*bend
            level=z+droop*t-(.13 if span>.45 else .28)*span*sin(t*pi)
            X=x+c*u-v*s
            Y=y+s*u+v*c
            h=w*(.36+1.23*snow)
            for k,(b,d) in enumerate(((0,h),(-.83*w,h*.59),(-1.06*w,-w*.12),(0,-w*r(.77,1.77)),(w,-w*.18),(.80*w,h*.62))):
                pts.append((X-b*s,Y+b*c,level+d))
                if j==0:continue
                q=base+6*(j-1)
                a=q+k
                b=q+(k+1)%6
                faces.append((a,b,b+6,a+6))
                classes.append(1 if k in (0,5) and snow>.23 and (j!=4 or snow>.58) else 0)
    full=[1.44,1.92,1.64,1.32][seed]
    lean=r(-.32,.32)
    foot=[.5,1.04,1.84,.12][seed]
    for j in range(35):
        h=foot+(9.96-foot)*j/34.
        a=r(0,tau)
        for k in range(rng.integers(5,9)):
            a+=r(.57,1.12)
            if r(0,1)<.145:continue
            l=full*pow((10.18-h)/10.,[.77,.57,.49,.87][seed])*r(.5,1.24)
            z=h+r(-.126,.125)
            x=lean*h/10
            tip=-l*r(.02,.48)+.09
            branch((x,0,z),a,l,.077*l+.017,0,tip,r(.27,.96))
            for side in (-1,1):
                for v in range(9):
                    u=(v+r(.11,1.06))/9.65
                    span=(1.34-u)*l*r(.15,.43)+.052
                    branch((x+l*u*cos(a),l*u*sin(a),z+u*tip-.13*l*sin(u*pi)),a+side*r(.49,1.34),span,span*.216+.018,side*r(.01,.14)*span,-span*r(.13,1.38),r(.09,1.07))
    for j in range(9):
        a,beta=j*tau/9,(j+1)*tau/9
        n=len(pts)
        for z,w in [(-1.,.16),(10.,.016)]:
            for angle in [a,beta]:
                pts.append((lean*z/10+w*cos(angle),w*sin(angle),z))
        faces.append((n,n+1,n+3,n+2))
        classes.append(0)
    newmesh('SpruceAlp'+str(seed),np.asarray(pts),np.asarray(faces),['Pine','Frost'],np.asarray(classes))
print('FOREST DONE')
