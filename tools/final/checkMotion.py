"""Check delivered clips including decode, default hold, opening and old cache isolation."""
import subprocess as sp,numpy as np,sys,os,re
from pathlib import Path
ff=os.getenv("FFMPEG","ffmpeg")
folder=Path(sys.argv[1])
def clip(f,wh,n):
    p=sp.run([ff,'-hide_banner','-xerror','-threads','3','-i',f,'-filter_threads','2',
        '-vf','scale=-2:420:flags=area','-pix_fmt','rgb24','-f','rawvideo','-'],capture_output=True,check=True)
    s=p.stderr.decode(errors='ignore')
    fmt=next(l for l in s.splitlines() if 'Video: h264' in l)
    assert '60 fps' in fmt and 'yuv420p' in fmt and wh in fmt,fmt
    w=int(re.search(r'Video: rawvideo.*? (\d+)x420',s)[1])
    v=np.frombuffer(p.stdout,dtype=np.uint8).reshape(-1,420,w,3)
    if n: assert len(v)==n,(f,len(v))
    diff=np.abs(np.diff(v.astype('int16'),axis=0)).mean(axis=(1,2,3))
    print(f.name,'peak, last three 0.2s, stop MAE',*[round(float(x),3) for x in
          (diff.max(),diff[-36:-24].mean(),diff[-24:-12].mean(),diff[-12:].mean(),np.abs(v[-4].astype(float)-v[-1]).mean())],flush=True)
    if n:
        assert diff[-12:].mean()<max(.20,diff.max()*.08)
        assert np.abs(v[-4].astype(float)-v[-1]).mean()<.35
        peak=diff.argmax()
        neighbors=diff[max(0,peak-4):peak+5]
        print('peak frame',int(peak)+2,neighbors.round(2))
        assert diff.max()<2.5*np.median(neighbors) and diff.max()>.25
    return v
for name in sys.argv[2:]:
    fabric=name in ('velvet_v1','moire_v1')
    season=name in ('abyss_v1','alpine_v1','arctic_v1','eclipse_v1','star_v1','parade_v1','jupiter_v1','polar_v1','express_v1','hoarfrost_v2','horizon_v2','saturn_v2','earth_v1','noel_v2','horizon_v1','saturn_v1','hoarfrost_v1','noel_v1')
    modern=season or fabric or name=='cymatics_v1'
    ring=modern or name in ('resonance_1','morphogenesis_v1','kinetic_v1','infinity_v1','cascade_v1','domino_v1','beyond_v1','leviathan_v1')
    old=not ring and not name.endswith(('_2','_3'))
    cover,inner,phone=(120,210,330) if ring else (145,181,325)
    c=clip(folder/(name+'_cover.mp4'),'1080x2520',None if old else cover)
    i=clip(folder/(name+'_inner.mp4'),'2256x2504',None if old else inner)
    if modern or name in ('morphogenesis_v1','kinetic_v1','infinity_v1','cascade_v1','domino_v1','beyond_v1','leviathan_v1'):
        # The inner clip moves within 100ms, before the main expansion.
        assert np.abs(i[6].astype(float)-i[0]).mean()>.35
    if old: continue
    p=clip(folder/(name+'_phone.mp4'),'1080x2520',phone)
    def single(role,k,vf):
        return np.frombuffer(sp.check_output([ff,'-v','error','-threads','3','-i',folder/(name+'_'+role+'.mp4'),
           '-vf',f'select=eq(n\\,{k}),'+vf,'-frames:v','1','-pix_fmt','rgb24','-f','rawvideo','-']),dtype=np.uint8)
    a=single('cover',cover-3,'crop=1080:2504:0:8')
    b=single('inner',0,'crop=1080:2504:588:0')
    seam=abs(a.astype('int16')-b).mean()
    assert seam<5,seam
    def wings(frame): return np.mean(np.concatenate((frame[:,:94],frame[:,-94:]),axis=1).max(axis=-1)>30)
    first,last=wings(i[0]),wings(i[-1])
    print('seam %.3f, wings %.2f -> %.2f'%(seam,first,last),flush=True)
    # For full-bleed pairs, measure content on both sides of the actual cover.
    if fabric or name in ('cascade_v1','domino_v1','beyond_v1','leviathan_v1'):
        for frame in (c[0],c[-1]):
            for side in (frame[:,:32],frame[:,-32:]):
                assert (side.max(axis=2)>20).mean()>.45
        assert np.mean(c[-1][:52]) < 153
    assert last>.12
    if season or fabric or name in ('aurora_3','origami_3','cascade_v1','domino_v1','beyond_v1','leviathan_v1'):
        assert first>.12
    else:
        assert first<.02
    if name in ('origami_2','origami_3'):
        assert min(f[175:330,:82].mean() for f in i[-35:])>10
