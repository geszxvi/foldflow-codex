"""Verify exported display clips, stills, seam, and a reopened .blend frame.
Usage: python verify-preview.py ffmpeg Ribbons <gate-directory> <review-directory>
"""
import sys
import numpy as np
from pathlib import Path
from PIL import Image
from subprocess import run, PIPE
theme=sys.argv[2]
gates=Path(sys.argv[3])
d=Path(sys.argv[4])
def decode(name,n,h,w):
    r=run([sys.argv[1],'-hide_banner','-xerror','-i',d/(name+'.mp4'),'-pix_fmt','rgb24','-f','rawvideo','-'],stdout=PIPE,stderr=PIPE,check=True)
    metadata=r.stderr.decode(errors='replace')
    fmt=next(l for l in metadata.splitlines() if 'Video: h264' in l)
    print(fmt)
    assert '30 fps' in fmt and f'{w}x{h}' in fmt
    f=np.frombuffer(r.stdout,dtype=np.uint8).reshape((n,h,w,3))
    v=np.array([np.abs(a.astype('f')-b).mean() for a,b in zip(f,f[1:])])
    print(n, 'frame diff min/med/max/peak',v.min(),np.median(v),v.max(),v.argmax()+1)
    assert v.min()>0
    if name in ('Cover','Inner'):
        assert v.max()<3*np.median(v), f'{name}: inspect frame {v.argmax()+2}'
    return f
c=decode('Cover',73,630,270)
i=decode('Inner',91,626,564)
m=decode(theme,163,666,600)
def still(path):return np.array(Image.open(d/'Frames'/path))
assert np.array_equal(still("Cover-073.png")[2:-2],still("Inner-073.png")[:,147:-147])
delta=np.abs(c[-1,2:-2].astype(float)-i[0,:,147:-147])
print('Shared crop loss',delta.mean(),np.percentile(delta,95))
assert delta.mean()<5
for name,keys in [('Cover',[1,37,73]),('Inner',[73,118,163])]:
    for k in keys:
        src=np.array(Image.open(gates/f'gate_{k:03}.png'))
        assert np.array_equal(still(f'{name}-{k:03}.png'),src[:,147:-147] if name=='Cover' else src[2:-2])
print('All source crops exact')
reopened=np.array(Image.open(gates/'check_073.png'),float)
orig=np.array(Image.open(gates/'gate_073.png'),float)
print('Reopened MAE',abs(orig-reopened).mean())
assert abs(orig-reopened).mean()<.5
prev=None
changes=[]
for k in range(1,164):
    a=np.asarray(Image.open(gates/f'gate_{k:03}.png'),dtype='f')
    if theme=='Ribbons':
        assert a[250:500,:120].mean()>15, f'Missing shaded folds on frame {k}'
    if prev is not None:
        changes.append(np.abs(a-prev).mean())
    prev=a
print('Gate motion min / median / peak',min(changes),np.median(changes),max(changes))
assert 0<min(changes) and max(changes)<3*np.median(changes)
