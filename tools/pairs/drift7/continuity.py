"""Look for hard cuts or frozen segments in the actual compressed stream."""
import check,numpy as np
from pathlib import Path
base=Path(__file__).parent/'release7'/'collection'
for k in ('cover','inner','phone'):
    path=base/('snowdrift_v7_'+k+'.mp4')
    w={'cover':270,'inner':564,'phone':270}[k]
    result=check.decode(path,f'scale={w}:628:flags=area,crop={w}:186:0:278')
    frames=np.frombuffer(result.stdout,np.uint8).reshape(-1,186,w,3)
    y=(.229*frames[:,:,:,0]+.676*frames[:,:,:,1]+.095*frames[:,:,:,2]).astype('f4')
    motion=np.abs(np.diff(y,axis=0)).mean(axis=(1,2))
    peak=np.argmax(motion)
    print(k,'peak',peak,round(motion[peak],3),'mean every 10 frames',*(round(float(motion[j:j+10].mean()),2) for j in range(0,len(motion),10)))
    print('adjacent frame spikes:',[int(j) for j in range(2,len(motion)-2) if motion[j]>max(1.0,2.4*np.median(motion[j-2:j+3]))])
