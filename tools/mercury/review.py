"""Create screen crops and an illustrative unfolding preview from 564 x 630 PNGs.
Usage: python review.py <gate-directory> <review-directory> [ffmpeg executable] [design]
"""
from pathlib import Path
import subprocess
import sys

gates = Path(sys.argv[1])
dest = Path(sys.argv[2])
ffmpeg = sys.argv[3] if len(sys.argv)>3 else 'ffmpeg'
design = sys.argv[4] if len(sys.argv)>4 else 'Mercury'
if design not in ('Mercury','Silk','Ribbons'):
    raise ValueError(design)
dest.mkdir(exist_ok=True,parents=True)
stills = dest / 'Frames'
stills.mkdir(exist_ok=True)
for i in range(1,164):
    if not (gates/f'gate_{i:03}.png').is_file():
        raise FileNotFoundError(f'Missing preview frame {i}')

def run(*args):
    subprocess.run([ffmpeg,'-hide_banner','-v','error','-y',*args],check=True)

def video(name,start,count,filters):
    run('-framerate','30','-start_number',str(start),'-i',gates/'gate_%03d.png',
        '-vf',filters+',scale=out_color_matrix=bt709:flags=accurate_rnd+full_chroma_int,format=yuv420p',
        '-frames:v',str(count),'-an','-c:v','libx264','-preset','slow','-crf','12',
        '-colorspace','bt709','-color_primaries','bt709','-color_trc','bt709',
        '-movflags','+faststart',dest/(name+'.mp4'))

for name,crop,keys in [('Cover','crop=270:630:147:0',[1,37,73]),
                       ('Inner','crop=564:626:0:2',[73,118,163])]:
    video(name,keys[0],keys[-1]-keys[0]+1,'format=rgb24,'+crop)
    inputs=[]
    for i in keys:
        path=stills/f'{name}-{i:03}.png'
        run('-i',gates/f'gate_{i:03}.png','-vf',crop,'-frames:v','1',path)
        inputs.extend(['-i',path])
    run(*inputs,'-filter_complex',
        '[0]pad=iw+12:ih:0:0:0x23252a[a];[1]pad=iw+12:ih:0:0:0x23252a[b];'
        '[a][b][2]hstack=inputs=3,pad=iw+24:ih+24:12:12:0x23252a',
        '-frames:v','1',dest/(name+'.png'))

# The expanding matte illustrates the change of displays only in the review clip.
# All original pixels stay in place. Frame 73 = N 72.
ease='(0.5-0.5*cos(PI*clip((N-72)/14,0,1)))'
dx=f'max(0,abs(X-299.5)-115-147*{ease})'
dy=f'max(0,abs(Y-332.5)-295+2*{ease})'
a=f'clip(20.5-hypot({dx},{dy}),0,1)'
filters=['format=gbrp','pad=600:666:18:18:black']
expr=':'.join(f"{ch}='lerp({bg},{ch}(X,Y),{a})'" for ch,bg in zip('rgb',[33,35,41]))
video(design,1,163,','.join(filters)+',geq='+expr)
