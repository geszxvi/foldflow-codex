from pathlib import Path
import numpy as np,subprocess as sp,sys,json
for role in sys.argv[1:]:
 n={'cover':120,'inner':150,'phone':270}[role]
 for v in [8,9]:
  p=Path('collection')/f'slice_v{v}_{role}.mp4'
  q=json.loads(sp.check_output(['ffprobe','-v','error','-select_streams','v','-show_entries','stream=time_base:packet=pts','-of','json',p]))
  a,b=map(int,q['streams'][0]['time_base'].split('/'))
  assert len(q['packets'])==n and np.all(np.diff([k['pts'] for k in q['packets']])*60*a==b)
  raw=sp.check_output(['ffmpeg','-v','error','-threads','2','-i',p,'-filter_threads','1','-vf','scale=360:-2:flags=area','-pix_fmt','gray','-f','rawvideo','-'])
  frames=np.frombuffer(raw,np.uint8).reshape(n,-1)
  dif=np.abs(np.diff(frames.astype(np.int16),axis=0)).mean(axis=1)
  assert len(frames)==n
  print(role,v,'60fps. Mean luma difference in 100 ms bins, last second:',np.round(dif[-60:].reshape(10,6).mean(1),2),'hold entry',round(dif[-8],3),flush=True)
  if role=='inner':
   buf=sp.check_output(['ffmpeg','-v','error','-threads','2','-sseof','-0.05','-i',p,'-filter_threads','1','-vf','crop=900:900','-frames:v','1','-pix_fmt','rgb24','-f','rawvideo','-'])
   rgb=np.frombuffer(buf,np.uint8).reshape(900,900,3).astype(float)
   y,x=np.mgrid[-450:450,-450:450]
   r=np.hypot(x,y)
   mask=(r>35)&(r<385)
   phase=(np.arctan2(-y,x)+3.135-2.18*np.log(.20+r/828)-.224*.206*r/np.hypot(r,124.2))*29/(2*np.pi)
   d=np.abs(phase-np.round(phase))
   l=rgb.mean(axis=2)
   print('P99 RGB spread, P99 between blades, % gap pixels > 65:',np.percentile(np.ptp(rgb,axis=2)[mask],99),np.percentile(l[mask&(d>.36)],99),round(100*np.mean(l[mask&(d>.36)]>65),3),flush=True)
