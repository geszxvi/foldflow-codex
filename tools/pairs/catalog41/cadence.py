from pathlib import Path
import numpy as np,subprocess as sp
for role,n in [('cover',120),('inner',150)]:
 p=Path('collection/slice_v8_'+role+'.mp4')
 raw=sp.check_output(['ffmpeg','-v','error','-threads','2','-i',p,'-filter_threads','1','-vf','scale=360:-2:flags=area','-pix_fmt','gray','-f','rawvideo','-'])
 frames=np.frombuffer(raw,np.uint8).reshape(n,-1)
 dif=np.abs(np.diff(frames.astype(np.int16),axis=0)).mean(axis=1)
 d=dif[9:n-8-(21 if n==120 else 26)]
 print(role,'active duplicates',sum(dif[:n-8]==0),'cruise MAE min/median/max',np.percentile(d,[0,50,100]), 'adjacent ratio range',np.percentile(d[1:]/d[:-1],[0,100]))
