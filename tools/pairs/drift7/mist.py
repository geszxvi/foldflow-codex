from pathlib import Path
import sys
root=Path(__file__).parent
sys.path.insert(0,str(root))
import assets
from materials import *
for j,name in enumerate(['Flurry','Mist','Air']):
    import materials
    start(name)
    mat=materials.mat
    prop(mat,'two_sided',True)
    prop(mat,'shading_model',u.MaterialShadingModel.MSM_UNLIT)
    prop(mat,'blend_mode',u.BlendMode.BLEND_TRANSLUCENT)
    def uv(i):return expr('TextureCoordinate',coordinate_index=i)
    offset=custom((root/'flakes.hlsl').read_text().replace('PASS',str(j)),P=expr('WorldPosition'),driver=expr('ActorPositionWS'),cameraPosition=expr('CameraPositionWS'),tc=uv(0),seed=uv(1),uvA=uv(2),uvB=uv(3))
    put('WORLD_POSITION_OFFSET',offset)
    if name=='Mist':
        opacity=custom("""float2 s=tc*2.-1.;
float d=dot(s,s);
float n=Texture2DSample(ice,iceSampler,tc*.21+uvA).r;
float a=saturate((1.-d)*1.8+(n-.38)*2.1)*saturate(1.-d);
return a*(.045+uvA.y*.14)*smoothstep(.05,.4,uvA.x);""",tc=uv(0),uvA=uv(2),ice=tex('snow_field_aerial_4k'))
        put('EMISSIVE_COLOR',custom('float t=pow(saturate(dot(-viewRay,normalize(float3(-.413,.91,.286)))),5.); return float3(.53,.60,.78)+float3(1.63,.88,.36)*t;',viewRay=expr('CameraVectorWS')))
    else:
        opacity=custom('float2 s=tc*2.-1.;return .87*(1.-smoothstep(.21,1.,dot(s,s)));',tc=uv(0))
        put('EMISSIVE_COLOR',(1.66,1.87,2.13))
    prop(opacity,'output_type',u.CustomMaterialOutputType.CMOT_FLOAT1)
    put('OPACITY',opacity)
    save()
u.log('STUDIO snow ready')
