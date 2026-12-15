"""Verify the alternate inner cuts. Optional second argument: published originals."""
import hashlib, os, re, subprocess as sp, sys
from pathlib import Path
import numpy as np
ff = os.getenv("FFMPEG","ffmpeg")
root = Path(sys.argv[1])
refs = Path(sys.argv[2]) if len(sys.argv)>2 else None
hashes = {
    'magnetism_v1':'1faae3fb15938dd0be6b717cb00360bcd845c03ddb7582092beb272f521114e5',
    'resonance_v2':'2abaa0932302f32d8e969225cffdfc0c6ef6b21dff510cc324d033c4ea9da1ae'
}
def read(p, vf):
    r = sp.run([ff,'-hide_banner','-xerror','-threads','3','-i',p,'-filter_threads','2','-vf',vf,
                '-pix_fmt','rgb24','-f','rawvideo','-'],capture_output=True,check=True)
    fmt=next(l for l in r.stderr.decode(errors='ignore').splitlines() if 'Video: h264' in l)
    assert '60 fps' in fmt and 'yuv420p' in fmt and 'bt709' in fmt,fmt
    return np.frombuffer(r.stdout,dtype=np.uint8).reshape(-1,313,282,3)
def delta(a,b):
    return float(np.abs(a.astype(np.float32)-b).mean())
for name, digest in hashes.items():
    p = root/(name+'_inner.mp4')
    assert hashlib.sha256(p.read_bytes()).hexdigest()==digest
    x = read(p,'scale=282:313:flags=area')
    assert len(x)==210
    mv = [delta(x[0],x[k]) for k in (3,6,12,18,30)]
    print(name,'MAE from opening at 50/100/200/300/500ms',mv,'end hold',delta(x[-5],x[-1]),flush=True)
    assert delta(x[-5],x[-1])<.35 and mv[1]>.05 and mv[2]>.25
    if refs:
        old = read(refs/p.name,'scale=282:313:flags=area')
        before = [delta(old[0],old[k]) for k in (3,6,12,18,30)]
        print('previous',before, 'same pose at start/end',delta(x[0],old[0]),delta(x[-1],old[-1]),flush=True)
        assert delta(x[0],old[0])<2 and delta(x[-1],old[-1])<2
        assert mv[1]>before[1] and mv[2]>before[2]
        def joint(p, n, crop):
            return np.frombuffer(sp.check_output([ff,'-v','error','-i',p,'-vf',f'select=eq(n\\,{n}),crop=1080:2504:{crop}',
                '-frames:v','1','-pix_fmt','rgb24','-f','rawvideo','-']),dtype=np.uint8)
        seam = delta(joint(refs/(name+'_cover.mp4'),119,'0:8'),joint(p,0,'588:0'))
        print('cover to inner seam',seam,flush=True)
        assert seam<5
