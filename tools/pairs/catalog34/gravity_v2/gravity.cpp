#include<bits/stdc++.h>
using namespace std;
struct V{
 float x,y,z;
 V operator+(V a)const{return{x+a.x,y+a.y,z+a.z};}
 V operator-(V a)const{return{x-a.x,y-a.y,z-a.z};}
 V operator*(float f)const{return{x*f,y*f,z*f};}
 V cross(V a)const{return{y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x};}
 V unit()const{return *this*(1/sqrtf(x*x+y*y+z*z));}
 V rot(float a)const{return{x*cosf(a)-y*sinf(a),x*sinf(a)+y*cosf(a),z};}
 V roll(float a)const{return{x,y*cosf(a)-z*sinf(a),z*cosf(a)+y*sinf(a)};}
};
float sq(float a){return a*a;}
float bell(float a){float h=1/(1+a*a);return h*h;}
float sat(float x){return min(1.f,max(0.f,x));}
float smooth(float x){x=sat(x);return x*x*(3-2*x);}
float ease(float x){x=sat(x);return x*x*x*(10+x*(6*x-15));}
const float tau=6.283185307f;
struct RGB{unsigned char r,g,b;};
vector<RGB> img;
vector<float> zbuf;
int W,H;
V glass(V p,V n,float t){
 float f=abs(n.z);
 V r=n*(2*n.z)-V{0,0,1};
 float a=r.y+.35*r.x+.23*r.z+.3*p.x+.19*sinf(t+3*p.y);
 float b=r.x-.46*r.y+.31*r.z+.45*p.y;
 float g=n.y+.46*n.x+.34*p.x-.1*cosf(t*1.7);
 float d=.022+.04*(1-f);
 auto env=[&](float h){
 return .12+.7*smooth((h+.66)*8)-.69*smooth((h-.13)*12)+.76*smooth((h-.34)*9)
 +.94*bell((h+.82)*12)+.55*bell((h-.235)*29)-.64*bell((h-.72)*26);};
 float spec=.72*bell((b-.63)*13)+.82*bell((b+.76)*26)+.7*bell((a+.32)*30)+.43*bell((g+.58)*29);
 float trans=.83-.68*bell((g+.17)*8)-.67*bell((b+.3)*6)-.42*bell((g-.46)*24);
 float base=.012+.47*trans-.22*bell((a-.225)*12)-.22*bell((g+.17)*10)+spec;
 float rim=.23+.77*smooth(f*2.7);
 float shadow=(.68+.32*smooth(p.z*1.45+.7));
 auto ch=[&](float shift,float bias){return 252*sat((base+.68*env(a+shift)+bias)*rim*shadow);};
 return {ch(-d,-.04),ch(0,0),ch(d,.118+.13*bell((a-.225)*10))};
}
void draw(float t,bool phone){
 fill(img.begin(),img.end(),RGB{});fill(zbuf.begin(),zbuf.end(),-10);
 float h=sat(t-1),q=sat(t);
 for(int k=-32;k<104;k++){
 float u=(k-35.5f)/39;
 float phase=3.1f*u;
 float pulse=smooth((h*1.52f-.26f*u-.01f)/1.07f);
 float lift=.055f+.09f*q+.135f*pulse;
 auto path=[&](float y){
 float a=4.85f*y+2.05f*u-1.6f*t+.32f*sinf(1.47f*u+.75f*y-t);
 float b=2.64f*y-1.76f*u+1.23f*t;
 float x=u+lift*sinf(a)+(.052f+.071f*h)*sinf(b)+(.09f*q+.21f*h)*y;
 float z=lift*cosf(a)+.11f*cosf(b)+.068f*sinf(6*u-2*t);
 return V{x,y,z};
 };
 // Interpolate cross-section lighting in strand coordinates.
 constexpr int step=12, bins=20;
 V table[2][bins+1];
 auto sample=[&](int row,int slot){
 float y=(H*.5f-row)/1260;
 V pt=path(y);
 if(abs(pt.x)>W/2520.f+.06f)return;
 V T=(path(y+.001f)-path(y-.001f)).unit(),N=V{T.y,-T.x,0}.unit(),B=N.cross(T);
 float depth=smooth(.52f+1.75f*pt.z);
 float shine=.5f+.5f*cosf(pt.y*5.7f+phase*1.72f-t*3);
 float light=(.62f+.38f*depth)*(.65f+.35f*shine);
 for(int b=0;b<=bins;b++){
 float s=2.f*b/bins-1,v=sqrtf(max(0.f,1-s*s));
 V c=glass(pt,N*s+B*v,t)*light; float hue=sin(7*pt.y+phase*1.52f-2*t); c.x*=.91f+.09f*hue; c.y*=.95f+.05f*cosf(5*pt.y-phase+t); c.z*=.94f-.06f*hue;
 table[slot][b]=c;
 }};
 sample(0,0);
 V prev=path((H*.5f+1)/1260),pt=path(H*.5f/1260);
 for(int j=0;j<H;j++){
 int slot=(j/step)%2;
 if(j%step==0)sample(j+step,1-slot);
 V next=path((H*.5f-j-1)/1260);
 if(abs(pt.x)>W/2520.f+.022f){prev=pt;pt=next;continue;}
 float center=W*.5f+1260*pt.x;
 float depth=smooth(.52f+1.75f*pt.z);
 float shine=.5f+.5f*cosf(pt.y*5.7f+phase*1.72f-t*3);
 float radius=2.62f+2.7f*depth+.93f*shine;
 float width=radius*sqrtf(1+sq(630*(prev.x-next.x)));
 float r=float(j%step)/step;
 for(int i=max(0,int(center-width));i<=min(W-1,int(center+width));i++){
 float s=(i+.5f-center)/width,aa=sat(width+.5f-abs(i+.5f-center));
 float v=sqrtf(max(0.f,1-s*s));
 int id=j*W+i;
 float z=pt.z+.001f*radius*v;
 if(zbuf[id]>z)continue;
 zbuf[id]=z;
 float b=sat(.5f+.5f*s)*bins;
 int ix=min(bins-1,int(b));float f=b-ix;
 auto lookup=[&](int row){return table[row][ix]*(1-f)+table[row][ix+1]*f;};
 V c=lookup(slot)*(1-r)+lookup(1-slot)*r;
 RGB old=img[id];
 img[id]={(unsigned char)(aa*c.x+(1-aa)*old.r),(unsigned char)(aa*c.y+(1-aa)*old.g),(unsigned char)(aa*c.z+(1-aa)*old.b)};
 }
 prev=pt;pt=next;
 }}
 fwrite(img.data(),3,img.size(),stdout);
}
int main(int argc,char**argv){
 string role=argv[1];bool inner=role=="inner",phone=role=="phone";
 W=inner?2256:1080;H=inner?2504:2520;
 int n=inner?210:phone?330:120;
 img.resize(W*H);zbuf.resize(W*H);
 for(int i=0;i<n;i++){
 if(argc>2&&i!=atoi(argv[2]))continue;
 float u=i/float(n-1);
 if(inner||phone)u=min(1.f,u/.946f);
 float t=inner?1+ease(u)+u*powf(1-u,3)*1.12f:phone?2*(ease(u)+1.08f*u*powf(1-u,3)):ease(u/.93);
 draw(t,phone);}
}
