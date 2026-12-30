#include "motion.h"
#include<bits/stdc++.h>
using namespace std;
struct V{
 float x,y,z;
 V operator+(V a)const{return{x+a.x,y+a.y,z+a.z};}
 V operator-(V a)const{return{x-a.x,y-a.y,z-a.z};}
 V operator*(float f)const{return{x*f,y*f,z*f};}
 V cross(V a)const{return{y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x};}
 V unit()const{return *this*(1/sqrtf(max(1.e-30f,x*x+y*y+z*z)));}
 V rot(float a)const{return{x*cosf(a)-y*sinf(a),x*sinf(a)+y*cosf(a),z};}
 V roll(float a)const{return{x,y*cosf(a)-z*sinf(a),z*cosf(a)+y*sinf(a)};}
};
float sq(float a){return a*a;}
float bell(float a){float h=1/(1+a*a);return h*h;}
float sat(float x){return min(1.f,max(0.f,x));}
float smooth(float x){x=sat(x);return x*x*(3-2*x);}
float ease(float x){x=sat(x);return x*x*x*(10+x*(6*x-15));}
const float tau=6.283185307f;
const int M=288,N=81;
V pos[M][N],col[M][N];
struct RGB{unsigned char r,g,b;};
vector<RGB> img;
vector<float> zbuf;
int W,H;
void tri(V a,V b,V c,V l,V m,V n){
 V u=b-a,v=c-a;
 float area=u.x*v.y-u.y*v.x;
 if(area>=-1e-6)return;
 int x0=max(0,int(ceilf(min({a.x,b.x,c.x})))),x1=min(W-1,int(max({a.x,b.x,c.x})));
 int y0=max(0,int(ceilf(min({a.y,b.y,c.y})))),y1=min(H-1,int(max({a.y,b.y,c.y})));
 float inv=1/area;
 if(x1<x0||y1<y0)return;
 V A=a,B=b,C=c;
 if(A.y>B.y)swap(A,B);
 if(B.y>C.y)swap(B,C);
 if(A.y>B.y)swap(A,B);
 float ac=(C.x-A.x)/max(.000001f,C.y-A.y),ab=(B.x-A.x)/max(.000001f,B.y-A.y),bc=(C.x-B.x)/max(.000001f,C.y-B.y);
 for(int y=y0;y<=y1;y++){
 float left=A.x+ac*(y-A.y),right=y<B.y?A.x+ab*(y-A.y):C.x+bc*(y-C.y);
 if(left>right)swap(left,right);
 int last=min(x1,int(right+1));
 for(int x=max(x0,int(left-.1f));x<=last;x++){
 float h=((x-a.x)*v.y-(y-a.y)*v.x)*inv,k=((y-a.y)*u.x-(x-a.x)*u.y)*inv;
 if(h<-.00001||k<-.00001||h+k>1.00001)continue;
 int i=y*W+x;float z=a.z+h*u.z+k*v.z;if(z<zbuf[i])continue;
 zbuf[i]=z;V color=l*(1-h-k)+m*h+n*k;
 img[i]={(unsigned char)color.x,(unsigned char)color.y,(unsigned char)color.z};
 }
}
}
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
 float rim=.065+.935*smooth((f-.115f)*2.2f);
 float shadow=(.68+.32*smooth(p.z*1.45+.7));
 auto ch=[&](float shift,float bias){return 252*sat((base+.68*env(a+shift)+bias)*rim*shadow);};
 return {ch(-d,-.04),ch(0,0),ch(d,.118+.13*bell((a-.225)*10))};
}
#include "core.h"
void draw(float t,bool phone){
 fill(img.begin(),img.end(),RGB{});fill(zbuf.begin(),zbuf.end(),-10);
 float q=1,h=1;
 float a=min(1.f,t),b=max(0.f,t-1);
 if(phone && abs(t-1)<.34f){b=sq(t-.66f)/1.36f;a=t-b;}
 float angle=orbitAngle(a,b);
 float pitch=.165f*(1-a);
 float phaseOffset=(-3*(1-a))*tau/29;
 float scale=(1030-65*(1-a)+212*b)*1.f;
 float xoff=(1.07f+.39f*(1-a))*(1-b);
 float yoff=(-.41f+.65f*(1-a))*(1-b);
 for(int layer=0;layer<29;layer++){
 float u=(layer-14)/14.f;
 float spread=smooth((q-.1f*(u+1))/.8f);
 float cut=smooth((q-.155f*(1+u))/.44f);
 float fan=h;
 float y=u*(.81f+.235f*spread);
 float phi=.18f*(1-q);
 float size=powf(1-.94f*sq(u),.31f);
 float width=size*.454f*(1-h)+1.16f*h;
 float depth=size*.34f*(1-h)+.21f*h;
 float offset=0;
 float half=.0286f-.002f*spread+.031f*h;
 float curve=tau*layer/29*h-tau*14/29*h,twist=angle+curve;
 float cx=h*(1.29f+.004f*sinf(3*(curve+phaseOffset))),cy=y*(1-h);
 auto world=[&](V a){
 V p{a.x*cosf(phi)-a.z*sinf(phi)+offset,a.y,a.z*cosf(phi)+a.x*sinf(phi)};
 float rho=1.16f+p.x;
 float radius=rho*(1.f+.13f/(rho+.15f));
 radius*=1.f+.003f*sinf(3*(curve+phaseOffset));

 float z=p.z*radius/sqrtf(radius*radius+.15f*.15f);
 float extra=(.81f+.235f*spread)/(tau*14/29)*(1-h);
 float shift=extra*(h>0.0001f?sinf(curve)/h:u*3.03326f);
 float dx=-shift*tanf(curve*.5f);
 float bend=h*(2.18f*logf(.20f+max(0.f,radius))+.224f*z);
 V point=(V{radius,p.y*radius*(1+.87f*expf(-radius*6)),z}.rot(curve)+V{dx,shift,0}).rot(bend);
 if(h==0)point={p.x,p.y+y,p.z};
 return point.roll(pitch).rot(angle)+V{xoff,yoff,0};};
 for(int i=0;i<M;i++){
 float a=tau*i/M,c=cosf(a),s=sinf(a);
 float rad=powf(sq(sq(c))+sq(sq(s)),-.25f);
 for(int j=0;j<N;j++){
 float v=(j-40)/40.f,b=min(1.f,abs(v)*2),f=max(0.f,2*abs(v)-1);
 float edge=1-cosf(1.5707963f*b);
 float r=1-f;
 float z=copysignf((half-.009f)*sinf(b*1.5707963f)+.009f*(1-r*r),v);
 float du=clamp(v*2,-1.f,1.f)/28.f;
 float skin=powf(max(.0001f,1-sq((u+du)*28/29)),.45f);
 V solid{c*rad*.454f*skin*r,du*.81f,s*rad*.34f*skin*r};
 V piece{c*rad*(width-half*edge)*r,z,s*rad*(depth-half*edge)*r};
 pos[i][j]=world(solid*(1-cut)+piece*cut);
 }}
 for(int i=0;i<M;i++)for(int j=0;j<N;j++){
 V a=pos[(i+1)%M][j]-pos[(i+M-1)%M][j],b=pos[i][min(j+1,N-1)]-pos[i][max(j-1,0)];
 V n=(j==0||j==N-1)?V{0,j==0?-1.f:1.f,0}.rot(curve).roll(pitch).rot(angle):b.cross(a).unit();
 float ao=.64f+.36f*smooth((1-abs(n.y*cosf(twist)-n.x*sinf(twist)))*1.8f+.17f*fan);
 if(j>40)ao+=(1-ao)*powf(max(0.f,cosf(curve+phaseOffset-14*tau/29)),160);
 V p=pos[i][j]; float core=expf(-70*(p.x*p.x+p.y*p.y));
 col[i][j]=glass(p,n,t)*ao*(1-.32f*core)+V{67,70,78}*core;
 }
 for(auto &row:pos)for(V&p:row){float X=p.x,Y=p.y;p.x=W*.5+X*scale;p.y=H*.5-Y*scale;}
 for(int i=0;i<M;i++)for(int j=0;j<N-1;j++){
 int k=(i+1)%M,l=j+1;
 #define FACE(a,b,c,d,e,f) tri(pos[a][b],pos[c][d],pos[e][f],col[a][b],col[c][d],col[e][f])
 FACE(i,j,i,l,k,l);FACE(i,j,k,l,k,j);
 }
 }
silver(angle,pitch,scale,xoff,yoff);
 fwrite(img.data(),3,img.size(),stdout);
}
int main(int argc,char**argv){
 string role=argv[1];
 bool inner=role=="inner",phone=role=="phone";
 W=inner?3384:1620;H=inner?3756:3780;
 int count=inner?150:phone?270:120;
 img.resize(W*H);zbuf.resize(W*H);
 for(int i=argc>2?count-8:0;i<count;i++){
 if(i<=count-8)draw(positionAt(i,count),phone);
 else fwrite(img.data(),3,img.size(),stdout);
 if(i%30==0)cerr<<role<<" "<<i<<endl;
 }}
