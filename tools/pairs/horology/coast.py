"""Second cover cut only, with an integrated smoothstep speed and a fixed end pose."""
import bpy as b, importlib.util, sys
from pathlib import Path
src,target=sys.argv[sys.argv.index('--')+1:]
root=Path(target).resolve()
root.mkdir(parents=True,exist_ok=True)
spec=importlib.util.spec_from_file_location('pipeline',Path(src))
pipeline=importlib.util.module_from_spec(spec)
spec.loader.exec_module(pipeline)
s=b.context.scene
pipeline.configure(s,28)
s.cycles.denoising_use_gpu=True
r=s.render
r.resolution_x,r.resolution_y=2256,2520
r.image_settings.compression=8
r.border_min_x=.22
r.border_max_x=.78
r.use_crop_to_border=False
# 60 frames of drive, 52 frames of coast, an eight-frame terminal hold.
# Speed is flat and then strictly decreases. Both end derivatives are zero.
def time_at(i):
    f=i-1
    u=max(0,(f-60)/52)
    return 1+112*(f-52*(u**3-.5*u**4))/86
for i in range(1,114):
    path=root/f'out{i:03}.png'
    if path.exists():continue
    t=time_at(i)
    s.frame_set(int(t),subframe=t-int(t))
    r.use_border=(i<113)
    r.filepath=str(root/'current.png')
    b.ops.render.render(write_still=True)
    (root/'current.png').replace(path)
    print('FRAME',i,t,flush=True)
