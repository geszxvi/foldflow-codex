import unreal as u
from pathlib import Path
root=Path(__file__).resolve().parent
tools=u.AssetToolsHelpers.get_asset_tools()
def prop(obj,k,v):obj.set_editor_property(k,v)
def load(path):
    name=path.stem
    ref='/Game/Stock/'+name
    if u.EditorAssetLibrary.does_asset_exist(ref):
        return u.load_asset(ref)
    task=u.AssetImportTask()
    for k,v in dict(filename=str(path),destination_path='/Game/Stock',automated=True,save=True,replace_existing=True).items():prop(task,k,v)
    if path.suffix=='.fbx':
        opts=u.FbxImportUI()
        for k,v in dict(import_mesh=True,import_materials=False,import_textures=False,import_animations=False,import_as_skeletal=False,automated_import_should_detect_type=False,mesh_type_to_import=u.FBXImportType.FBXIT_STATIC_MESH).items():prop(opts,k,v)
        data=opts.get_editor_property('static_mesh_import_data')
        for k,v in dict(combine_meshes=True,generate_lightmap_u_vs=False,auto_generate_collision=False,convert_scene=True,convert_scene_unit=True,force_front_x_axis=False,build_nanite=name.startswith('Spruce') or name in ('Slope','Fell','Cirque'),normal_import_method=u.FBXNormalImportMethod.FBXNIM_IMPORT_NORMALS).items():
            try:prop(data,k,v)
            except Exception as e:u.log_warning('SKIP '+str(e))
        prop(task,'options',opts)
        prop(task,'factory',u.FbxFactory())
    tools.import_asset_tasks([task])
    out=task.get_editor_property('imported_object_paths')
    assert out,str(path)
    return u.load_asset(out[0])
for f in sorted(root.glob('*.fbx')):
    mesh=load(f)
    u.log('STUDIO '+str(f.stem)+' '+str(mesh.get_bounding_box())+' '+str([str(m.material_slot_name) for m in mesh.get_editor_property('static_materials')]))
for f in ['snow_field_aerial_4k.jpg','sky.png','alps.jpg']:
    u.log('STUDIO '+str(load(root.parent/'drift4'/f)))
u.EditorAssetLibrary.save_directory('/Game/Stock')
u.log('STUDIO ASSETS OK')
