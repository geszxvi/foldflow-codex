"""Build two silent, fast-start teasers per video wallpaper from the published cuts."""
from pathlib import Path
import re, subprocess as sp, json, os, sys, concurrent.futures, urllib.request, hashlib
root=Path.cwd()
assets=root/'collection'
assets.mkdir(exist_ok=True)
cache=root/'source'
cache.mkdir(exist_ok=True)
ff=os.getenv('FFMPEG','ffmpeg')
feed=json.loads(Path('input.json').read_text('utf-8-sig'))
base=sys.argv[1]
def local(name):
    for d in [Path(x) for x in sys.argv[2:]]+[cache]:
        if (d/name).is_file() and (d/name).stat().st_size:return d/name
    assert Path(name).name==name
    data=urllib.request.urlopen(base.rstrip('/')+'/'+name,timeout=50).read()
    assert b'ftyp' in data[:16]
    (cache/name).write_bytes(data)
    return cache/name
def make(x):
    for k in ('cover','inner','phone'):
        if k not in x:return
    c,i,p=[local(x[k]) for k in ('cover','inner','phone')]
    def clip(inputs,filter,key):
        name='quick13_'+x['id']+'_'+key+'.mp4'
        if key in ('cover_preview','inner_preview'):
            name='demo14_'+x['id']+'_'+key.split('_')[0]+'.mp4'
        f=assets/name
        if not f.exists() or not f.stat().st_size:
            sp.run([ff,'-v','error','-y',*sum((['-threads','2','-i',v] for v in inputs),[]),'-filter_complex_threads','2','-filter_complex',filter,'-an','-c:v','libx264','-preset','fast','-threads','3','-crf','19','-maxrate','2400k','-bufsize','3200k','-movflags','+faststart',f],check=True)
        sp.run([ff,'-v','error','-xerror','-i',f,'-f','null','-'],check=True)
        x[key]=name
    # Match the pixel scale at the join and let the width expand against black.
    clip([c,i],'[0:v]fps=30,scale=496:1152:flags=lanczos,setsar=1,pad=1040:1152:272:0,setpts=PTS-STARTPTS[a];[1:v]fps=30,scale=1040:1152:flags=lanczos,setsar=1,setpts=PTS-STARTPTS[b];[a][b]concat=n=2:v=1:a=0,format=yuv420p','preview')
    clip([p],'[0:v]fps=30,scale=504:1176:flags=lanczos,setsar=1,format=yuv420p','phone_preview')
    for k,size in [('cover','540:1260'),('inner','1128:1252')]:
        clip([c if k=='cover' else i],f'[0:v]fps=30,scale={size}:flags=lanczos,setsar=1,format=yuv420p',k+'_preview')
    x.setdefault('work',re.sub(r'_(?:v|bl)?[0-9]+\Z','',re.sub(r'_p[0-9]+\Z','',x['id'])))
    x['revision']=x['id']
    x.update(cover_bytes=c.stat().st_size,inner_bytes=i.stat().st_size,phone_bytes=p.stat().st_size)
    print(x['id'],flush=True)
with concurrent.futures.ThreadPoolExecutor(3) as pool:
    list(pool.map(make,feed['items']))
feed['version']+=1
Path('output.json').write_text(json.dumps(feed,ensure_ascii=False,indent=1)+'\n','utf-8')
