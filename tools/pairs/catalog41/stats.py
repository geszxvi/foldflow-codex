from pathlib import Path
import numpy as np,subprocess as sp,sys,json
def stats(v,role):
 inner=role=='inner'
 p=Path('collection')/f'slice_v{v}_{role}.mp4'
 stream=json.loads(sp.check_output(['ffprobe','-v','error','-select_streams','v','-show_entries','stream=time_base,bit_rate,level,r_frame_rate,width,height:packet=pts,size,duration','-of','json',p]))
 s=stream['streams'][0]; packets=stream['packets']; n=len(packets)
 assert n==({5:[120,210,330],6:[180,300,480],7:[120,150,270],8:[120,150,270]}[v]['cover inner phone'.split().index(role)])
 a,b=map(int,s['time_base'].split('/'))
 assert np.all(np.diff([k['pts'] for k in packets])*60*a==b)
 sizes=np.array([int(k['size']) for k in packets])
 avg=float(s['bit_rate'])/1e6
 peak=max(np.convolve(sizes,np.ones(15),'valid'))*32/1e6
 print('v',v,role,n,'60fps, Mbps avg / peak 250ms',round(avg,2),round(peak,2),flush=True)
 if role=='phone':return
 w,h=s['width'],s['height']
 speed=[]
 y,x=np.mgrid[0:h:18,0:w:18]
 for i in range(n):
  if v==5:
   t0=min(1,i/(200 if inner else 112))
   t=1-(1-t0)**2*(1+.96*t0)+inner
  else:
   length=n-8;up=26 if v==6 else 9;down=(64 if inner else 42) if v==6 else (26 if inner else 21);full=length-.5*(up+down)
   if i>=length:u=1
   elif i<up:u=(i-up/np.pi*np.sin(np.pi*i/up))*.5/full
   elif i>length-down:
    r=length-i;u=1-(r-down/np.pi*np.sin(np.pi*r/down))*.5/full
   else:u=(i-.5*up)/full
   t=inner+u
  a,b=min(1,t),max(0,t-1)
  A=-.7+1-a-2.435*b; P=.165*(1-a)
  if v==7:A+=(-3*(1-a)+10*b)*2*np.pi/29
  if v==8:A+=(-3*(1-a))*2*np.pi/29
  S=(1030-65*(1-a)+212*b)/1.5
  X=(1.07+.39*(1-a))*(1-b); Y=(-.41+.65*(1-a))*(1-b)
  def phase(x,y):
   xy=((x-w/2)/S-X+1j*((h/2-y)/S-Y))*np.exp(-1j*A)
   z=xy.real+1j*xy.imag/np.cos(P)
   return (np.angle(z)-2.18*np.log(.20+abs(z)))*29/(2*np.pi),abs(z)
  f,r=phase(x,y);mask=(r<2.35)&(r>.025)
  if i:
   step=np.abs((f-prev+14.5)%29-14.5)
   g=np.hypot((phase(x+1,y)[0]-f+14.5)%29-14.5,(phase(x,y+1)[0]-f+14.5)%29-14.5)
   speed.append(np.percentile((step/g)[mask],[50,95,99]))
  prev=f
 print('modeled px/frame, peak of median, p95 and p99:',np.round(np.max(speed,axis=0),2),flush=True)
for role in sys.argv[1:]:
 for v in [7,8]:stats(v,role)
