#include <cstdio>
#include <cstdlib>
#include <vector>
#include <algorithm>
using namespace std;
// Suppress isolated subpixel reflections in black gaps. Keep wide edges and the central tip.
int main(int argc,char**argv){
 int w=atoi(argv[1]),h=atoi(argv[2]),size=w*h*3/2;
 vector<unsigned char> frame(size),src(w*h),low(w*h);
 while(fread(frame.data(),1,size,stdin)==size){
 copy_n(frame.begin(),w*h,src.begin());
 for(int i=w+1;i<w*h-w-1;i++)
 low[i]=min({src[i],src[i-1],src[i+1],src[i+w],src[i-w]});
 for(int y=2;y<h-2;y++)for(int x=2;x<w-2;x++){
 int i=y*w+x;int l=src[i];
 if(l<25)continue;
 int target=max({low[i],low[i-1],low[i+1],low[i-w],low[i+w]});
 int delta=max(0,l-target);
 int weight=clamp(2*(110-target),0,100);
 int dx=x-w/2,dy=y-h/2;
 int fade=clamp((dx*dx+dy*dy-225)/25,0,100);
 frame[i]=l-delta*weight*fade/10000;
 }
 if(fwrite(frame.data(),1,size,stdout)!=size)return 1;
 }}
