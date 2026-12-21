import unreal as u
from pathlib import Path
root=Path(__file__).parent
lib=u.MaterialEditingLibrary
tools=u.AssetToolsHelpers.get_asset_tools()
def prop(obj,k,v):obj.set_editor_property(k,v)
def expr(name,**args):
    v=lib.create_material_expression(mat,getattr(u,'MaterialExpression'+name),-500,0)
    for k,arg in args.items():prop(v,k,arg)
    return v
def put(name,value):
    if isinstance(value,tuple):
        value=expr('Constant3Vector',constant=u.LinearColor(*value,1.))
    if type(value) in (float,int):value=expr('Constant',r=float(value))
    assert lib.connect_material_property(value,'',getattr(u.MaterialProperty,'MP_'+name)),name
def custom(code,**args):
    node=expr('Custom',code=code)
    pins=[]
    for name in args:
        pin=u.CustomInput()
        prop(pin,'input_name',name)
        pins.append(pin)
    prop(node,'inputs',pins)
    for name,input_ in args.items():assert lib.connect_material_expressions(input_,'',node,name)
    return node
def tex(name):return expr('TextureObject',texture=u.load_asset('/Game/Stock/'+name))
def start(name):
    global mat
    path='/Game/Surface/'+name
    if u.EditorAssetLibrary.does_asset_exist(path):
        mat=u.load_asset(path)
        lib.delete_all_material_expressions(mat)
    else:mat=tools.create_asset(name,'/Game/Surface',u.Material,u.MaterialFactoryNew())
    u.log('STUDIO material '+name)
def save():
    lib.recompile_material(mat)
    u.EditorAssetLibrary.save_loaded_asset(mat)
def create():
    start('Alpine')
    prop(mat,'two_sided',True)
    prop(mat,'shading_model',u.MaterialShadingModel.MSM_UNLIT)
    prop(mat,'is_sky',True)
    put('EMISSIVE_COLOR',custom((root/'sky.hlsl').read_text(),viewRay=expr('CameraVectorWS'),peak=tex('alps'),nebula=tex('sky')))
    save()
    start('Road')
    put('BASE_COLOR',custom((root/'road.hlsl').read_text().replace('stamp-.','timer.x-.').replace('stamp+.','timer.x+.'),pos=expr('WorldPosition'),ice=tex('snow_field_aerial_4k'),timer=expr('ActorPositionWS')))
    put('ROUGHNESS',.42)
    put('NORMAL',custom('float2 uv=pos.xy*.00124; float val=Texture2DSample(ice,iceSampler,uv).g; float a=Texture2DSample(ice,iceSampler,uv+float2(.001,0)).g; float b=Texture2DSample(ice,iceSampler,uv+float2(0,.001)).g; return normalize(float3((val-a)*.53,(val-b)*.53,1.));',pos=expr('WorldPosition'),ice=tex('snow_field_aerial_4k')))
    save()
    for name,color,metal,rough in [
        ('Crest',(.36,.044,.014),.47,.24),('Gold',(.94,.52,.155),.69,.25),
        ('Radiator',(.02,.02,.02),.39,.57),('Optic',(.045,.094,.162),.52,.092),
        ('Carcoat',(.115,.151,.185),.78,.232),('Rubber',(.013,.015,.017),.04,.59),
        ('Interior',(.018,.021,.027),.07,.5),('Lacquer',(.012,.014,.017),.4,.225),
        ('Graphite',(.10,.12,.14),.87,.21),('Rotor',(.23,.248,.273),.86,.34),
        ('RedCaliper',(.64,.009,.004),.42,.24),('Trim',(.629,.67,.716),.93,.117),
        ('Tint',(.021,.039,.065),.16,.057),('Crystal',(.045,.069,.096),.14,.079),
        ('Ruby',(.20,.002,.001),.46,.16),('LedRed',(.95,.005,.001),.1,.14),
        ('LedWhite',(.55,.75,1.),.14,.16),('Bank',(.62,.728,.84),.02,.58),
        ('Slate',(.045,.054,.072),.09,.61),('Pine',(.031,.055,.076),.02,.61),('Frost',(.53,.641,.76),.0,.62),('Pole',(.82,.13,.01),0.,.48)]:
        start(name)
        if name in ('Tint','Crystal','Ruby'):
            prop(mat,'blend_mode',u.BlendMode.BLEND_TRANSLUCENT)
            prop(mat,'translucency_lighting_mode',u.TranslucencyLightingMode.TLM_SURFACE_PER_PIXEL_LIGHTING)
            put('OPACITY',dict(Tint=.49,Crystal=.142,Ruby=.32)[name])
        else:prop(mat,'two_sided',True)
        if name in ('Slate','Frost','Bank'):
            color=custom('float2 uv=(pos.xy+pos.z*float2(.37,.84))*.0013;float detail=Texture2DSample(ice,iceSampler,uv).g;float pit=Texture2DSample(ice,iceSampler,uv*4.).g;return '+('float3(.091,.106,.133)*(.21+1.6*detail+.64*pit)+.15*smoothstep(.73,.88,detail);' if name=='Slate' else 'float3(.54,.65,.78)*(.76+.41*detail+.22*pit);'),pos=expr('WorldPosition'),ice=tex('snow_field_aerial_4k'))
        if name=='Carcoat':
            prop(mat,'shading_model',u.MaterialShadingModel.MSM_CLEAR_COAT)
            put('CUSTOM_DATA0',.95)
            put('CUSTOM_DATA1',.066)
            color=custom('float a=Texture2DSample(ice,iceSampler,(pos.xy+pos.z*.56)*.013).r; float salt=saturate(.61+a*1.72-pos.z*.048);return lerp(float3(.208,.294,.40),float3(.63,.69,.74),salt*salt);',pos=expr('LocalPosition'),ice=tex('snow_field_aerial_4k'))
        if name=='Radiator':
            color=custom('float fin=step(.73,frac(p.z*1.27));float rail=step(.88,frac(p.x*.33));return float3(.61,.71,.83)*(.005+.046*max(rail,fin));',p=expr('LocalPosition'))
        if name=='Optic':
            put('EMISSIVE_COLOR',custom('float2 uv=float2(abs(p.x)-70.4,p.z-69.0); float2 lens=(abs(uv)-float2(2.84,1.77))/float2(1.34,.86);float glow=1.-smoothstep(.66,1.17,length(lens));return float3(.51,.737,1.)*(.44+22.*glow+3.*exp(-.53*dot(uv,uv)));',p=expr('LocalPosition')))
        if name=='Crest':
            color=custom('float gold=step(.53,frac(p.z*1.23))*step(.69,abs(p.x));return lerp(float3(.29,.012,.008),float3(.87,.41,.09),gold);',p=expr('LocalPosition'))
        if name=='LedRed':put('EMISSIVE_COLOR',custom('return pos.y>origin.y?float3(2.6,3.8,5.6):float3(16.,.012,.003);',pos=expr('WorldPosition'),origin=expr('ActorPositionWS')))
        if name=='LedWhite':put('EMISSIVE_COLOR',(20.,31.,52.))
        put('BASE_COLOR',color)
        put('METALLIC',metal)
        put('ROUGHNESS',rough)
        save()
    u.log('STUDIO Materials OK')
if __name__=='__main__':create()
