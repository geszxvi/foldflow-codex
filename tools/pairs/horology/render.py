"""Production pass. Use only a fresh directory for each change of scene/settings."""
import bpy as b, sys, importlib.util
from pathlib import Path
src, target=sys.argv[sys.argv.index('--')+1:]
root=Path(target).resolve()
root.mkdir(parents=True,exist_ok=True)
spec=importlib.util.spec_from_file_location('pipeline',Path(src))
pipeline=importlib.util.module_from_spec(spec);spec.loader.exec_module(pipeline)
s=b.context.scene
pipeline.configure(s,28)
s.cycles.denoising_use_gpu=True
r=s.render
r.resolution_x,r.resolution_y=2256,2520
r.resolution_percentage=100
r.image_settings.compression=8
r.border_min_x=.22
r.border_max_x=.78
r.use_crop_to_border=False
def shot(stem,t):
    path=root/(stem+'.png')
    if path.exists():return
    s.frame_set(int(t),subframe=t-int(t))
    # No lateral area needed before the reveal. Overscan keeps denoising off the join.
    r.use_border=(t<113)
    r.filepath=str(root/'current.png')
    b.ops.render.render(write_still=True)
    (root/'current.png').replace(path)
    print('FRAME',stem,flush=True)
for i in [113,316,1]+list(range(2,316)):
    shot(f'm{i:03}',i)
for i in range(317,322):
    import shutil
    shutil.copyfile(root/'m316.png',root/f'm{i:03}.png')
for i in range(90,113):
    x=(i-89)/24
    shot(f'c{i:03}',89+24*(x+x**3*(4-7*x+3*x*x)))
