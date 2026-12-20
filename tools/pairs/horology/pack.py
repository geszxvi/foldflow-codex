"""Encode Calibre in an isolated output directory. No network or catalog writes."""
from pathlib import Path
import subprocess as sp
import sys, os, json
from concurrent.futures import ThreadPoolExecutor

source, dest, helpers, teasers = map(lambda arg:Path(arg).resolve(),sys.argv[1:5])
sys.path.insert(0,str(helpers))
import encode, check
name='calibre_v1'
dest.mkdir(exist_ok=True,parents=True)
os.chdir(dest)
folder=dest/'collection'
folder.mkdir(exist_ok=True)
entry=dict(id=name,name='Механизм времени',name_en='The Mechanics of Time',
           thumb=name+'_thumb.jpg',phone_thumb=name+'_phone.jpg')
for role in encode.LENGTHS:
    entry[role]=f'{name}_{role}.mp4'
encode.preflight(source)
def video(role):
    target=folder/entry[role]
    tmp=target.with_suffix('.partial.mp4')
    w,h=encode.SIZES[role]
    vf=('scale=2256:2520:flags=lanczos+accurate_rnd+full_chroma_int:out_color_matrix=bt709,'
        f'format=yuv420p,crop={w}:{h},setsar=1')
    end=dict(cover=112,inner=203,phone=315)[role]
    args=[encode.FF,'-v','error','-n','-xerror','-threads','4','-f','image2pipe',
          '-framerate','60','-vcodec','png','-i','-','-filter_threads','3','-vf',vf,
          '-an','-c:v','libx264','-preset','medium','-crf','16','-threads','7',
          '-maxrate','52M' if role=='inner' else '38M','-bufsize','52M','-g','330','-bf','0',
          '-force_key_frames',f'expr:eq(n,{end})','-colorspace','bt709','-color_primaries','bt709',
          '-color_trc','bt709','-movflags','+faststart',str(tmp)]
    if target.exists():raise FileExistsError(target)
    with sp.Popen(args,stdin=sp.PIPE) as proc:
        with proc.stdin:
            for fn in encode.sequence(role):
                proc.stdin.write((source/fn).read_bytes())
        if proc.wait():raise RuntimeError('encode '+role)
    tmp.rename(target)
    print(role,target.stat().st_size,flush=True)
with ThreadPoolExecutor(max_workers=2) as pool:
    list(pool.map(video,['inner','cover','phone']))
check.check(folder,name)
def thumb(items,filt,key):
    args=sum((['-i',str(source/fn)] for fn in items),[])
    sp.run([encode.FF,'-v','error','-n',*args,'-filter_complex',filt,'-frames:v','1',
            '-q:v','2','-pix_fmt','yuvj444p',str(folder/entry[key])],check=True)
thumb(['m113.png','m316.png'],
      '[0:v]crop=1080:2520,scale=300:700:flags=lanczos,pad=318:700:0:0:black[c];'
      '[1:v]crop=2256:2504,scale=630:700:flags=lanczos[i];[c][i]hstack=inputs=2,setsar=1','thumb')
thumb(['m316.png'],'crop=1080:2520,scale=540:1260:flags=lanczos,setsar=1','phone_thumb')
Path('input.json').write_text(json.dumps(dict(version=0,items=[entry]),ensure_ascii=False),encoding='utf-8')
sp.run([sys.executable,str(teasers),'unused',str(folder)],check=True)
print('READY',flush=True)
