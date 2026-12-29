#pragma once
#include <algorithm>
#include <cmath>
using namespace std;
// Integral of a cosine speed ramp, constant cruise and cosine braking.
inline float positionAt(float i,int count) {
 const float pi=3.14159265359f;
 float len=count-8,up=count==480?38:26,down=count==180?42:count==300?64:70;
 float full=len-.5f*(up+down),s;
 if(i<=0)s=0;
 else if(i>=len)s=1;
 else if(i<up)s=(i-up/pi*sinf(pi*i/up))*.5f/full;
 else if(i>len-down){float r=len-i;s=1-(r-down/pi*sinf(pi*r/down))*.5f/full;}
 else s=(i-.5f*up)/full;
 return count==480?2*s:count==300?1+s:s;
}
struct Pose{
 float c,s,p,x,y,k;
 Pose(float i,int count,int w,int h){
 float t=positionAt(i,count),a=min(1.f,t),b=max(0.f,t-1);
 if(count==480 && abs(t-1)<.34f){b=(t-.66f)*(t-.66f)/1.36f;a=t-b;}
 float angle=-.7f+1-a-2.435f*b;
 c=cosf(angle);s=sinf(angle);p=cosf(.165f*(1-a));
 k=(1030-65*(1-a)+212*b)/1.5f;
 x=w*.5f+(1.07f+.39f*(1-a))*(1-b)*k;
 y=h*.5f-(-.41f+.65f*(1-a))*(1-b)*k;
 }
};
