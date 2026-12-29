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
 int count=w==2256?210:atoi(argv[3]),iFrame=0;
 while(fread(frame.data(),1,size,stdin)==size){
 float v=min(1.f,float(iFrame++)/(count-(w==2256?10:8)));
 float t=w==2256?2-(1-v)*(1-v)*(1+.96f*v):count==330?2*(1-(1-v)*(1-v)*(1+1.18f*v)):1-(1-v)*(1-v)*(1+.96f*v);
 float a=min(1.f,t),b=max(0.f,t-1);
 if(count==330 && abs(t-1)<.34f){b=(t-.66f)*(t-.66f)/1.36f;a=t-b;}
 float scale=(1030-65*(1-a)+212*b)/1.5f;
 int cx=lround(w*.5f+(1.07f+.39f*(1-a))*(1-b)*scale);
 int cy=lround(h*.5f-(-.41f+.65f*(1-a))*(1-b)*scale);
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
 int fade=clamp((dx*dx+dy*dy-225)/25,0,100);
 frame[i]=l-delta*weight*fade/10000;
 }
 if(fwrite(frame.data(),1,size,stdout)!=size)return 1;
 }}
