"""Motion in downloaded portrait assets. Independent of wall clock and device."""
from pathlib import Path
import numpy as np,subprocess as sp,sys,os
ff=os.getenv('FFMPEG','ffmpeg')
def read(p):
    data=sp.check_output([ff,'-v','error','-xerror','-threads','4','-i',p,'-vf','scale=144:336:flags=area','-f','rawvideo','-pix_fmt','rgb24','-'])
    return np.frombuffer(data,np.uint8).reshape(-1,336,144,3)
def changes(v):
    return np.abs(np.diff(v.astype('int16'),axis=0)).mean(axis=(1,2,3))
if __name__=='__main__':
    for p in sys.argv[1:]:
        v=read(p)
        d=changes(v)
        mid=np.convolve(d,np.ones(8)/8,'valid')[40:-50]
        print(Path(p).name,len(v),'minimum of 8-frame windows',round(mid.min(),3),'peak',round(d.max(),2),'final 3 x 12 frames',*[round(float(x.mean()),3) for x in np.split(d[-36:],3)],flush=True)
        assert mid.min()>.10,(p,mid.argmin()+40)
        assert d[-12:].mean()<max(.20,d.max()*.08)
        assert d[-24:-12].mean()<d[-36:-24].mean()
        assert abs(v[-4].astype(float)-v[-1]).mean()<.35
