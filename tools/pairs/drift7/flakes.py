import bpy as b, numpy as np
from pathlib import Path
root=Path(__file__).parent
b.ops.wm.read_factory_settings(use_empty=True)
# UV1 through UV3 carry the stable spawn seed, birth time, and spread and size.
for name,n in [('Flurry',19800),('Mist',2980),('Air',3540)]:
    rng=np.random.default_rng(n)
    v=np.array([[0,0,0],[.045,0,0],[.045,.045,0],[0,.045,0]])
    pos=rng.uniform(-1,1,(n,1,3))*np.array([3,5,.9])
    xyz=pos+v
    faces=np.arange(n*4).reshape(-1,4)
    m=b.data.meshes.new(name)
    m.from_pydata(xyz.reshape(-1,3).tolist(),[],faces.tolist())
    m.update()
    for i in range(4):
        uv=m.uv_layers.new(name='Texcoord'+str(i))
        if i==0:coords=np.tile(np.array([[0,0],[1,0],[1,1],[0,1]]),(n,1))
        else:coords=np.repeat(rng.random((n,2)),4,axis=0)
        uv.data.foreach_set('uv',np.asarray(coords,dtype='f4').ravel())
    obj=b.data.objects.new(name,m)
    b.context.collection.objects.link(obj)
    b.ops.object.select_all(action='DESELECT')
    obj.select_set(True)
    b.context.view_layer.objects.active=obj
    b.ops.export_scene.fbx(filepath=str(root/(name+'.fbx')),use_selection=True,bake_anim=False,axis_forward='-Y',axis_up='Z',apply_unit_scale=True,apply_scale_options='FBX_SCALE_ALL')
