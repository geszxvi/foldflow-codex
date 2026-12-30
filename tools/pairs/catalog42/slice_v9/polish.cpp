#include "motion.h"
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <vector>
#include <algorithm>
using namespace std;
// Suppress isolated subpixel reflections in black gaps. Keep wide edges and the central tip.
int main(int argc,char**argv){
 int w=atoi(argv[1]),h=atoi(argv[2]),size=w*h*3/2;
 vector<unsigned char> frame(size),src(w*h),low(w*h);
 int count=atoi(argv[3]),iFrame=0;
 vector<unsigned char> out(size);
 while(fread(frame.data(),1,size,stdin)==size){
 Pose origin(iFrame,count,w,h);
 int cx=lround(origin.x),cy=lround(origin.y);
 copy_n(frame.begin(),w*h,src.begin());
 for(int i=w+1;i<w*h-w-1;i++)
 low[i]=min({src[i],src[i-1],src[i+1],src[i+w],src[i-w]});
 for(int y=2;y<h-2;y++)for(int x=2;x<w-2;x++){
 int i=y*w+x;int l=src[i];
 if(l<25)continue;
 int target=max({low[i],low[i-1],low[i+1],low[i-w],low[i+w]});
 int delta=max(0,l-target);
 int weight=clamp(2*(110-target),0,100);
 int dx=x-cx,dy=y-cy;
 if(dx*dx+dy*dy<.20f*origin.k*origin.k)continue;
 int fade=clamp((dx*dx+dy*dy-225)/25,0,100);
 frame[i]=l-delta*weight*fade/10000;
 }
 // Approximate a 234 degree shutter with nine samples along the
 // projected trajectory, using the plane of the shallow metallic spiral.
 if(iFrame>0 && iFrame<count-8){
 Pose before(iFrame-.325f,count,w,h),after(iFrame+.325f,count,w,h);
 for(int plane=0;plane<3;plane++){
 int f=plane?2:1,W=w/f,H=h/f,base=plane?w*h+(plane-1)*W*H:0;
 const unsigned char* src=frame.data()+base;
 unsigned char* dst=out.data()+base;
 auto shift=[&](float x,float y){
 float dx=(x*f-origin.x)/origin.k,dy=(origin.y-y*f)/origin.k;
 float u=origin.c*dx+origin.s*dy,v=(origin.c*dy-origin.s*dx)/origin.p;
 auto px=[&](Pose a){return a.x+a.k*(a.c*u-a.s*a.p*v);};
 auto py=[&](Pose a){return a.y-a.k*(a.s*u+a.c*a.p*v);};
 return pair<float,float>{(px(after)-px(before))/(f*9),(py(after)-py(before))/(f*9)};
 };
 auto [x0,y0]=shift(0,0);auto [x1,y1]=shift(W,0);auto [x2,y2]=shift(0,H);
 for(int y=0;y<H;y++)for(int x=0;x<W;x++){
 int i=y*W+x;
 int vx=lroundf(256*(x0+(x1-x0)*x/W+(x2-x0)*y/H));
 int vy=lroundf(256*(y0+(y1-y0)*x/W+(y2-y0)*y/H));
 if(abs(vx)+abs(vy)<12){dst[i]=src[i];continue;}
 int sum=0;
 for(int j=-4;j<=4;j++){
 int X=clamp(x*256+j*vx,0,256*(W-1)-1),Y=clamp(y*256+j*vy,0,256*(H-1)-1);
 const auto* r=src+(Y>>8)*W+(X>>8);
 int a=X&255,b=Y&255;
 sum+=((256-a)*r[0]+a*r[1])*(256-b)+((256-a)*r[W]+a*r[W+1])*b;
 }
 dst[i]=(sum+294912)/589824;
 }
 }
 frame.swap(out);
 }
 ++iFrame;
 if(fwrite(frame.data(),1,size,stdout)!=size)return 1;
 }
 return iFrame!=count;
}
