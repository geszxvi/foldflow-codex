"""Export the animated collection from full-res PNGs. Requires FFmpeg 7 with libx264."""
from pathlib import Path
import os,subprocess as sp,sys
ff=os.environ.get('FFMPEG','ffmpeg')
source=Path(sys.argv[1])
dest=Path(sys.argv[2])
dest.mkdir(exist_ok=True,parents=True)
name=sys.argv[3]
assert name in ('alloy_3','aurora_3','origami_3')
def path(n):
    return source/f'f_{n:03}.png'
def output(suffix):
    return dest/(name+'_'+suffix)
def run(*args):
    sp.run([ff,'-v','error','-y',*args],check=True)
def stream(n):
    return ['-threads','3','-framerate','60','-start_number',str(n),'-i',str(source/'f_%03d.png')]
def export(inputs,vf,role,n):
    # Both sides of the seam derive from the same raw frame. Keep the final pose
    # locked through the player's end hold and round-off in hardware decoders.
    filt='scale=out_color_matrix=bt709:flags=accurate_rnd+full_chroma_int,format=yuv420p'
    if name=='aurora_3': filt+=',hqdn3d=1.35:1.0:1.7:1.2'
    if name=='alloy_3': filt+=',hqdn3d=1.65:1.25:1.6:1.2'
    filt+=',setsar=1,settb=1/60,setpts=N[v]'
    target=output(role+'.mp4')
    run(*inputs,'-filter_complex_threads','3','-filter_complex',vf+filt,
        '-map','[v]','-frames:v',str(n),'-r','60','-fps_mode','cfr','-an','-c:v','libx264','-preset','fast',
        '-threads','5','-crf','18' if role!='phone' else '19','-maxrate','36M','-bufsize','54M',
        '-g','120','-pix_fmt','yuv420p','-colorspace','bt709','-color_primaries','bt709',
        '-color_trc','bt709','-movflags','+faststart',target)
    print(target.name,target.stat().st_size,flush=True)
for i in range(1,326):
    if not path(i).exists(): raise FileNotFoundError(path(i))
# End the cover reader before the resolution switches to the open gate.
cover=['-t','2.25',*stream(1)]
join=['-loop','1','-framerate','60','-t','0.166667','-i',path(145)]
base='[0]trim=end_frame=135,setpts=PTS-STARTPTS,setsar=1[c];[1]crop=1080:2520:588:0,trim=end_frame=10,setpts=PTS-STARTPTS,setsar=1[s];'
export(cover+join,base+'[c][s]concat=n=2:v=1:a=0,','cover',145)
end='trim=end_frame=174,tpad=stop_mode=clone:stop=7'
export(stream(145),'[0]crop=2256:2504:0:8,'+end+',','inner',181)
export(cover+join+stream(145),base+'[2]crop=1080:2520:588:0,'+end+',trim=start_frame=1,setpts=PTS-STARTPTS,setsar=1[i];[c][s][i]concat=n=3:v=1:a=0,','phone',325)
run('-i',path(145),'-i',path(325),'-filter_complex',
    '[0]crop=1080:2520:588:0,scale=300:700:flags=lanczos,pad=318:700:0:0:black[c];[1]crop=2256:2504:0:8,scale=630:700:flags=lanczos[i];[c][i]hstack=inputs=2,setsar=1',
    '-frames:v','1','-q:v','2','-pix_fmt','yuvj444p',output('thumb.jpg'))
run('-i',path(325),'-vf','crop=1080:2520:588:0,scale=540:1260:flags=lanczos','-q:v','2','-frames:v','1',output('phone.jpg'))
