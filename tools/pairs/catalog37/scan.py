import numpy as np,subprocess as sp,sys
from pathlib import Path
def edges(role,t):
 h=2504 if role=='inner' else 2520
 w=2256 if role=='inner' else 1080
 y=(h*.5-np.arange(h))/1260
 drift=t*.94
 a=max(t-1,0);wide=a*a*(3-2*a)
 mid=(.14+.145*wide)*np.sin(3.88*y-drift+.3)+(.076+.13*wide)*y+.04*np.sin(6.6*y-.7*drift+.8)
 gap=(.104+.024*t+.10*wide)*(1+.39*np.sin(4.5*y+1.23*drift+.35)+.115*np.cos(7.5*y-drift))
 for sign in (-1,1):
  edge=mid*sign+gap
  for k in range(3):
   p=y*(3.28+k*.52)+sign*(1.9+k*.77)-drift*(1.28-.2*k)
   if k:edge=edge+(.046+.017*t+.142*wide)*(1.08+.73*np.cos(p+1.66*k)+.21*np.sin(2*p))
   yield w/2-.5+sign*edge*1260,sign
def measure(im,role,t):
 h,w=im.shape
 y=np.arange(h)[:,None]
 out=[]
 for x,sign in edges(role,t):
  a=x[:,None]+sign*np.arange(-2,9)
  j=np.clip(a.astype(int),0,w-2)
  f=a-j
  v=(1-f)*im[y,j]+f*im[y,j+1]
  diff=np.abs(np.diff(v,2,axis=0)).mean(axis=1)
  mask=(x[1:-1]>=12)&(x[1:-1]<w-12)
  out.append([np.sum(d[m])/max(1,m.sum()) for d,m in zip(np.array_split(diff,3),np.array_split(mask,3))])
 return np.array(out)
for role in sys.argv[1:]:
 w,h,n=(2256,2504,210) if role=='inner' else (1080,2520,120)
 for v in [1,2]:
  file=Path('../canyon/collection' if v==1 else 'media/collection')/f'canyon_v{v}_{role}.mp4'
  cmd=['ffmpeg','-nostdin','-v','error','-xerror','-threads','2','-i',file,'-filter_threads','1','-vf','extractplanes=y','-pix_fmt','gray','-f','rawvideo','-']
  p=sp.Popen(cmd,stdout=sp.PIPE)
  result=[]
  for i in range(n):
   im=np.frombuffer(p.stdout.read(w*h),np.uint8).reshape(h,w)
   u=min(1.,i/(n-1)/(.966 if role=='inner' else .96))
   t=u**3*(10+u*(6*u-15))
   if role=='inner':t+=1+u*(1-u)**3*1.12
   elif v==2:t+=.95*u*(1-u)**3
   result.append(measure(im,role,t))
  assert p.wait()==0
  z=np.stack(result)
  np.save(f'{role}{v}.npy',z)
  print(role,v,'mean',z.mean().round(3),'thirds',z.mean((0,1)).round(2),'last',z[-1].mean(0).round(2),flush=True)
