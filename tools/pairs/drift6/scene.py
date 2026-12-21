from pathlib import Path
import unreal as u,sys,time,json,random
root=Path(__file__).parent
sys.path.insert(0,str(root))
from motion import *
from materials import prop,tools
opt=json.loads((root/'take.json').read_text())
if opt.get('rebuild'):
    import materials
    materials.create()
    import mist
stamp='T'+str(int(time.time()))
world='/Game/Map'+stamp
levels=u.get_editor_subsystem(u.LevelEditorSubsystem)
actors=u.get_editor_subsystem(u.EditorActorSubsystem)
assert levels.new_level(world)
def add(cls,x=0,y=0,z=0):
    return actors.spawn_actor_from_class(cls,u.Vector(x,y,z),u.Rotator(0,0,0))
def surface(name):
    m=u.load_asset('/Game/Surface/'+name)
    assert m,name
    return m
def mesh(name,place=(0,0,0),scale=(1,1,1),material=None,moving=False):
    a=add(u.StaticMeshActor,*place)
    m=a.static_mesh_component
    if moving:m.set_mobility(u.ComponentMobility.MOVABLE)
    asset=u.load_asset(('/Engine/BasicShapes/' if name in ['Cube','Sphere','Plane'] else '/Game/Stock/')+name)
    assert asset,name
    m.set_static_mesh(asset)
    if material:m.set_material(0,surface(material))
    else:
        for i,k in enumerate(asset.get_editor_property('static_materials')):
            label=str(k.material_slot_name)[2:].split('_')[0]
            m.set_material(i,surface(label))
    m.set_collision_enabled(u.CollisionEnabled.NO_COLLISION)
    a.set_actor_scale3d(u.Vector(*scale))
    return a
def light(cls,comp,point,intensity,rgb,rot=None):
    a=add(cls,*point)
    m=a.get_component_by_class(comp)
    m.set_mobility(u.ComponentMobility.MOVABLE)
    m.set_intensity(intensity)
    m.set_light_color(u.LinearColor(*rgb,1.))
    if rot:a.set_actor_rotation(u.Rotator(*rot),False)
    return a,m
def setpp(obj,**values):
    for k,v in values.items():
        try:
            prop(obj,'override_'+k,True)
            prop(obj,k,v)
        except Exception as e:u.log_warning('SKIP '+str(e))
sky=mesh('Sphere',(0,0,0),(6500,6500,6500),'Alpine')
sky.static_mesh_component.set_cast_shadow(False)
prop(sky.static_mesh_component,'visible_in_ray_tracing',False)
surfaceRoad=mesh('Cube',(0,0,-10),(154,196,.2),'Road',True)
mesh('Slope')
spray=[]
for tag in ['Flurry','Mist','Air']:
    obj=mesh(tag,material=tag,moving=True)
    smc=obj.static_mesh_component
    prop(smc,'bounds_scale',25.)
    prop(smc,'visible_in_ray_tracing',False)
    smc.set_cast_shadow(False)
    spray.append(obj)
random.seed(4400)
for i in range(250):
    y=random.uniform(-8400,7600)
    x=random.choice([-1,1])*random.uniform(1390,4920)+min(1400,.000052*max(0,y-700)**2)
    if y>4750 and abs(x-710+.45*(y-3000))<1140:continue
    if -900<y<3550 and abs(x)<1410:continue
    sc=random.uniform(.53,1.63)
    z=37+max(0,abs(x)-1300)*.05
    tree=mesh('Spruce'+str(i%2),(x,y,z),(sc,sc,sc))
    tree.set_actor_rotation(u.Rotator(0,0,random.uniform(0,360)),False)
for j in range(90):
    y=random.choice([-1,1])*random.uniform(7200,8930)
    x=random.uniform(-3540,4320)
    sc=random.uniform(.56,1.52)
    tree=mesh('Spruce'+str(j%2),(x,y,5),(sc,sc,sc))
    tree.set_actor_rotation(u.Rotator(0,0,random.uniform(0,360)),False)
for side in [-1,1]:
    for j in range(-5,7):
        y=j*1250+side*220
        x=side*923+min(1400,.000052*max(0,y-700)**2)
        mesh('Cube',(x,y,63),(.064,.064,1.32),'Bank')
        mesh('Cube',(x,y,132),(.067,.067,.33),'Pole')
car={k:mesh(k,moving=True) for k in ['Coach','WheelB','WheelP','WheelN']}
sun,dc=light(u.DirectionalLight,u.DirectionalLightComponent,(0,0,4200),5.35,(1.,.485,.197),(0,-15.99,-65.6))
prop(dc,'light_source_angle',1.42)
skyObj,sc=light(u.SkyLight,u.SkyLightComponent,(0,0,630),1.89,(.68,.862,1.))
prop(sc,'sky_distance_threshold',75000.)
sc.recapture_sky()
for side in [-1,1]:
    a,l=light(u.SpotLight,u.SpotLightComponent,(0,0,50),23.,(.58,.78,1.))
    l.set_outer_cone_angle(41.)
    l.set_inner_cone_angle(7.)
    l.set_attenuation_radius(800.)
    l.set_cast_shadows(False)
    car['Lamp'+str(side)]=a
# Soft reflected light from the snow outside the turn.
for xx,yy,zz,angle,brightness in [(1610,2330,605,168,3250),(-620,2700,620,20,1610),(765,4880,745,-113,2650)]:
    actor,soft=light(u.RectLight,u.RectLightComponent,(xx,yy,zz),brightness,(.72,.869,1.),(0,-21,angle))
    soft.set_intensity(brightness*.029)
    soft.set_source_width(1160.)
    soft.set_source_height(294.)
    soft.set_attenuation_radius(3430.)
    soft.set_cast_shadows(False)
# Helmet, dark visor and insulated suit behind the windshield.
occupant=[]
for X,Y,Z,width,length,height,finish in [
    (.373,-.28,.732,.451,.256,.512,'Interior'),(.373,-.325,.979,.247,.269,.281,'Graphite'),
    (.373,-.417,.98,.226,.139,.104,'Lacquer'),(.373,-.405,.918,.208,.126,.100,'Graphite'),
    (.164,-.386,.694,.131,.346,.154,'Interior'),(.573,-.386,.694,.132,.344,.154,'Interior'),
    (.215,-.525,.735,.116,.287,.117,'Rubber'),(.539,-.525,.735,.116,.287,.117,'Rubber')]:
    a=mesh('Sphere',material=finish,moving=True)
    occupant.append((a,(X,Y,Z),[width,length,height]))
cam=add(u.CineCameraActor)
cc=cam.get_cine_camera_component()
film=cc.get_editor_property('filmback')
prop(film,'sensor_width',56.*1080/2256 if opt.get('phone') else 56.)
prop(film,'sensor_height',56.*2520/2256)
prop(cc,'filmback',film)
lens=cc.get_editor_property('lens_settings')
prop(lens,'min_f_stop',.50)
prop(cc,'lens_settings',lens)
prop(cc,'current_aperture',0.81)
prop(cc,'current_focal_length',2650.*56./2256)
prop(cc,'constrain_aspect_ratio',True)
fs=cc.get_editor_property('focus_settings')
prop(fs,'focus_method',u.CameraFocusMethod.MANUAL)
prop(fs,'manual_focus_distance',740.)
prop(fs,'smooth_focus_changes',False)
prop(cc,'focus_settings',fs)
pp=cc.get_editor_property('post_process_settings')
setpp(pp,auto_exposure_method=u.AutoExposureMethod.AEM_MANUAL,auto_exposure_bias=-.45,auto_exposure_apply_physical_camera_exposure=False,bloom_intensity=.31,vignette_intensity=.37,motion_blur_amount=.92,motion_blur_max=8.,motion_blur_target_fps=60,lens_flare_intensity=.011,film_slope=.86,lumen_reflection_quality=2.,lumen_final_gather_quality=2.)
prop(cc,'post_process_settings',pp)
prop(cc,'post_process_blend_weight',1.)
assert levels.save_current_level()
seq=tools.create_asset('Seq'+stamp,'/Game',u.LevelSequence,u.LevelSequenceFactoryNew())
seq.set_display_rate(u.FrameRate(60,1))
n=len(opt['frames'])
seq.set_playback_start(0)
seq.set_playback_end(n)
def channels(actor):
    b=seq.add_possessable(actor)
    s=b.add_track(u.MovieScene3DTransformTrack).add_section()
    s.set_range(-50,n+8)
    return b,s.get_channels_by_type(u.MovieSceneScriptingDoubleChannel)
def scalar(name,path):
    track=component.add_track(u.MovieSceneFloatTrack)
    track.set_property_name_and_path(name,path)
    section=track.add_section()
    section.set_range(-50,n+8)
    return section.get_channels_by_type(u.MovieSceneScriptingFloatChannel)[0]
bind,view=channels(cam)
component=seq.add_possessable(cc)
component.set_parent(bind)
focus=scalar('ManualFocusDistance','FocusSettings.ManualFocusDistance')
zoom=scalar('CurrentFocalLength','CurrentFocalLength')
moves={k:channels(a)[1] for k,a in car.items()}
roadKeys=channels(surfaceRoad)[1]
particles=[channels(actor)[1] for actor in spray]
driver=[(channels(actor)[1],offset,scale) for actor,offset,scale in occupant]
def key(ch,row):
    for c,v in zip(ch,row):c.add_key(frm,float(v))
for j in range(-2,n+2):
    frm=u.FrameNumber(j)
    i=opt['frames'][max(0,min(n-1,j))]
    t=clock(i)
    x,y,a,eye,b,p,f=shot(t)
    h=degrees(a)
    dz=degrees(steering(t))
    def loc(X,Y,Z):
        return [(x+X*cos(a)-Y*sin(a))*100,(-y-X*sin(a)-Y*cos(a))*100,Z*100]
    if opt.get('phone'):
        magnification=1.-.11*sm((t-.97)/.62)-.389*sm((t-1.55)/1.22)+.083*sm((t-2.88)/.835)
        p+=atan(tan(.112)/magnification)-.112
        f*=magnification
    key(view,[eye[0]*100,-eye[1]*100,eye[2]*100,0,degrees(p),90-degrees(b),1,1,1])
    focus.add_key(frm,float(hypot(eye[0]-x,eye[1]-y)*100-38-47*abs(cos(b-a))))
    zoom.add_key(frm,float(f*56./2256))
    for group,offset,scale in driver:key(group,loc(*offset)+[0,0,-h]+scale)
    for group in particles:key(group,[t,0,0,0,0,0,1,1,1])
    key(roadKeys,[t,0,-10,0,0,0,154,196,.2])
    load=sm((t-.62)/1.19)
    key(moves['Coach'],loc(0,-.268,0)+[degrees(.009*exp(-((t-1.35)/.56)**2)-.005*load),degrees(.012*load),-h,1,1,1])
    for s,k in [(1,'WheelP'),(-1,'WheelN'),(0,'WheelB')]:
        spin=(10.3*t+.019*max(0,t-.7)**3+s*.8*a)/(.342 if s else .360)+(0 if s else 6*max(0.,t-1.16)**2/(.6+max(0.,t-1.16)))
        key(moves[k],loc(s*.80,-1.47 if s else .96665,.342 if s else .35914)+[degrees(spin),0,-h-(dz if s else 0),1,1,1])
        if s:key(moves['Lamp'+str(s)],loc(s*.656,-2.36,.655)+[0,-10,90-h-s*4,1,1,1])
cut=seq.add_track(u.MovieSceneCameraCutTrack).add_section()
cut.set_range(0,n)
bid=u.MovieSceneObjectBindingID()
prop(bid,'Guid',bind.get_id())
prop(cut,'CameraBindingID',bid)
assert u.EditorAssetLibrary.save_loaded_asset(seq)
u.log('STUDIO sequence ready '+str(n))
sub=u.get_editor_subsystem(u.MoviePipelineQueueSubsystem)
q=sub.get_queue()
assert not q.get_jobs()
job=q.allocate_new_job(u.MoviePipelineExecutorJob)
job.map=u.SoftObjectPath(world+'.'+world.split('/')[-1])
job.sequence=u.SoftObjectPath(seq.get_path_name())
conf=job.get_configuration()
settings=conf.find_or_add_setting_by_class(u.MoviePipelineOutputSetting)
settings.output_resolution=u.IntPoint(*opt['size'])
settings.output_directory=u.DirectoryPath(str(root/opt['folder']))
settings.file_name_format='ue_{frame_number}'
settings.override_existing_output=True
conf.find_or_add_setting_by_class(u.MoviePipelineDeferredPassBase)
conf.find_or_add_setting_by_class(u.MoviePipelineImageSequenceOutput_PNG)
aa=conf.find_or_add_setting_by_class(u.MoviePipelineAntiAliasingSetting)
aa.temporal_sample_count=opt.get('samples',1)
aa.render_warm_up_count=16
aa.engine_warm_up_count=16
aa.render_warm_up_frames=True
def done(executor,success):
    u.log('STUDIO MRQ success '+str(success))
    u.EditorPythonScripting.set_keep_python_script_alive(False)
    u.SystemLibrary.quit_editor()
ex=u.MoviePipelinePIEExecutor(sub)
ex.on_executor_finished_delegate.add_callable_unique(done)
sub.render_queue_with_executor_instance(ex)
u.EditorPythonScripting.set_keep_python_script_alive(True)
