"""Export a network collection pair using FFmpeg 7, libx264 and BT.709."""
import os,sys,subprocess as sp
from pathlib import Path
src,dst=map(Path,sys.argv[1:3])
dst.mkdir(parents=True,exist_ok=True)
name=sys.argv[3]
assert name in ('resonance_v2','magnetism_v1','morphogenesis_v1')
def target(role):
    return dst/(name+'_'+role)
def run(*args):
    sp.run([os.environ.get('FFMPEG','ffmpeg'),'-hide_banner','-v','error','-y',*args],check=True)
def stream(n):
    return ['-threads','3','-framerate','60','-start_number',str(n),'-i',src/'f_%03d.png']
def export(inputs,vf,role,n):
    filt='scale=out_color_matrix=bt709:flags=accurate_rnd+full_chroma_int,format=yuv420p,setsar=1,settb=1/60,setpts=N[v]'
    path=target(role+'.mp4')
    run(*inputs,'-filter_complex_threads','4','-filter_complex',vf+filt,
        '-map','[v]','-frames:v',str(n),'-r','60','-fps_mode','cfr','-an','-c:v','libx264','-preset','fast',
        '-threads','6','-crf','17' if role!='phone' else '18','-maxrate','35M','-bufsize','52M',
        '-g','120', *(['-bf','0','-x264-params','rc-lookahead=40'] if '--quick-inner' in sys.argv or name=='morphogenesis_v1' else []),'-pix_fmt','yuv420p','-colorspace','bt709','-color_primaries','bt709',
        '-color_trc','bt709','-movflags','+faststart',path)
    print(path.name,path.stat().st_size,flush=True)
if '--quick-inner' in sys.argv:
    export(stream(119),'[0]crop=2256:2504:0:8,','inner',210)
    sys.exit(0)
# Raw frame 119 is the reference pose on both screens. End the cover
# reader before the gate switches resolution. Reuse 119 during the hold.
cover=['-t','1.86666667',*stream(0)]
still=['-loop','1','-framerate','60','-t','0.13333333','-i',src/'f_119.png']
base='[0]trim=end_frame=112,setpts=PTS-STARTPTS,setsar=1[c];[1]crop=1080:2520:588:0,trim=end_frame=8,setpts=PTS-STARTPTS,setsar=1[s];'
if name=='resonance_v2':
    from shutil import copyfile
    old=Path(sys.argv[4])
    copyfile(old,target('cover.mp4'))
    assert old.read_bytes()==target('cover.mp4').read_bytes()
else:
    export(cover+still,base+'[c][s]concat=n=2:v=1:a=0,','cover',120)
export(stream(119),'[0]crop=2256:2504:0:8,','inner',210)
export(cover+still+stream(119),base+'[2]crop=1080:2520:588:0,trim=end_frame=210,setpts=PTS-STARTPTS,setsar=1[i];[c][s][i]concat=n=3:v=1:a=0,','phone',330)
run('-i',src/'f_119.png','-i',src/'f_329.png','-filter_complex',
    '[0]crop=1080:2520:588:0,scale=300:700:flags=lanczos,pad=318:700:0:0:black[c];[1]crop=2256:2504:0:8,scale=630:700:flags=lanczos[i];[c][i]hstack=inputs=2,setsar=1',
    '-frames:v','1','-q:v','2','-pix_fmt','yuvj444p',target('thumb.jpg'))
run('-i',src/'f_329.png','-vf','crop=1080:2520:588:0,scale=540:1260:flags=lanczos','-q:v','2','-frames:v','1',target('phone.jpg'))
