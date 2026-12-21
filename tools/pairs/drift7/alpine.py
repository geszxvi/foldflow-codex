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

def cliff(name,x,y,z):
    v=np.stack([x,y,z],2).reshape(-1,3)
    w=x.shape[1]
    j=np.arange(x.size).reshape(x.shape)[:-1,:-1].ravel()
    f=(j[:,None]+np.array([0,1,w,w,1,w+1])).reshape(-1,3)
    a,c,d=v[f].transpose(1,0,2)
    normals=np.cross(c-a,d-a)
    slope=normals[:,2]/np.maximum(np.linalg.norm(normals,axis=1),.000001)
    newmesh(name,v,f,['Slate','Frost'],slope>.61+.124*noise(a[:,0]*1.3,a[:,1]*1.3))
x,y=np.meshgrid(np.linspace(-57,-6,362),np.linspace(-68,54,553))
m=-x-13.2+noise(x*.11,y*.13)*2.+.053*(y+26)
k=np.clip(m/14.,0.,1.)
z=-1.38+k*(10.+6.*noise(x*.044,y*.064)+7.*ridges(x*.102,y*.12,6))+.46*np.maximum(m-16,0.)
z+=np.clip(m/4.,0,1)*(1.12*noise(x*.4,y*.3)+.55*ridges(x*.86,y*.98,4))
z+=.36*np.sin(z*1.65+x*.28)
cliff('Fell',x+.31*z,y+.13*z,z)
x,y=np.meshgrid(np.linspace(-202,172,433),np.linspace(46,234,258))
r=np.hypot(x,y)
z=-2.6+np.clip((r-59)/77.,0.,1.)*(24+14*noise(x*.013,y*.016)+32*ridges(x*.021,y*.024,7))
cliff('Cirque',x,y,z)
for i in range(3):
    a,e=np.meshgrid(np.linspace(-np.pi,np.pi,93),np.linspace(-1.564,1.564,56))
    x,y,z=np.cos(e)*np.cos(a),np.cos(e)*np.sin(a),np.sin(e)
    r=1.+.39*ridges(2*x+z*.76+i*12,2.4*y+z,5)
    cliff('Shard'+str(i),r*x+.28*z,r*y*.74,np.minimum(r*z,.79)*.85)
print('ALPINE DONE')
