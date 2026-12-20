"""Run with studio scripts on PYTHONPATH. Uses an isolated directory and local files only."""
from pathlib import Path
import subprocess as sp, sys, os, json
from concurrent.futures import ThreadPoolExecutor
import encode,check
root=Path(__file__).resolve().parent
src=root/'final'
dest=root/'release'
folder=dest/'collection'
folder.mkdir(exist_ok=True,parents=True)
os.chdir(dest)
name='snowdrift_v4'
entry=dict(id=name,name='Porsche 911 · Snow Drift',name_en='Porsche 911 · Snow Drift',
           thumb=name+'_thumb.jpg',phone_thumb=name+'_phone.jpg')
def ff(args):sp.run([encode.FF,'-v','error','-n',*args],check=True)
if not (dest/'junction.png').exists():
    ff(['-i',src/'m113.png','-vf','crop=1080:2520','-frames:v','1',dest/'junction.png'])
def frame(role,n):
    if role=='cover':
        if n>=113:return dest/'junction.png'
        return src/('m1.png' if n==1 else f'm-{n}.png')
    i=min(n+(112 if role=='inner' else 0),316)
    return src/f'{"p" if role=="phone" and i>=88 else "m"}{i}.png'
def video(role):
    entry[role]=f'{name}_{role}.mp4'
    target=folder/entry[role]
    if target.exists():return
    tmp=target.with_suffix('.partial.mp4')
    w,h=encode.SIZES[role]
    vf=('scale=iw:ih:flags=lanczos+accurate_rnd+full_chroma_int:out_color_matrix=bt709,'
        f'format=yuv420p,crop={w}:{h},setsar=1')
    end=dict(cover=112,inner=203,phone=315)[role]
    args=[encode.FF,'-v','error','-n','-xerror','-threads','4','-f','image2pipe',
          '-framerate','60','-vcodec','png','-i','-','-filter_threads','3','-vf',vf,
          '-an','-c:v','libx264','-preset','medium','-crf','16','-threads','7',
          '-maxrate','52M' if role=='inner' else '38M','-bufsize','52M','-g','330','-bf','0',
          '-force_key_frames',f'expr:eq(n,{end})','-colorspace','bt709','-color_primaries','bt709',
          '-color_trc','bt709','-movflags','+faststart',str(tmp)]
    with sp.Popen(args,stdin=sp.PIPE) as proc:
        with proc.stdin:
            for n in range(1,encode.LENGTHS[role]+1):
                proc.stdin.write(frame(role,n).read_bytes())
        if proc.wait():raise RuntimeError('encode '+role)
    tmp.rename(target)
    print(role,target.stat().st_size,flush=True)
with ThreadPoolExecutor(max_workers=2) as pool:
    list(pool.map(video,['inner','cover','phone']))
check.check(folder,name)
def thumb(items,filt,key):
    if (folder/entry[key]).exists():return
    args=sum((['-i',str(src/fn)] for fn in items),[])
    ff([*args,'-filter_complex',filt,'-frames:v','1','-q:v','2','-pix_fmt','yuvj444p',str(folder/entry[key])])
thumb(['m113.png','m316.png'],
      '[0:v]crop=1080:2520,scale=300:700:flags=lanczos,pad=318:700:0:0:black[c];'
      '[1:v]crop=2256:2504,scale=630:700:flags=lanczos[i];[c][i]hstack=inputs=2,setsar=1','thumb')
thumb(['p316.png'],'scale=540:1260:flags=lanczos,setsar=1','phone_thumb')
Path('input.json').write_text(json.dumps(dict(version=0,items=[entry]),ensure_ascii=False),encoding='utf-8')
sp.run([sys.executable,str(Path(sys.argv[1]).resolve() if len(sys.argv)>1 else root/'teasers.py'),'unused',str(folder)],check=True)
print('READY',flush=True)
