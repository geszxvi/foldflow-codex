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
V jade(V p,V n,float t){
 // Reflected strip lights, coloured internal bounce and dispersed caustics.
 V r=n*(2*n.z)-V{0,0,1};
 float f=1-n.z;
 float a=.83f*r.y+.31f*r.x-.28f*r.z+.12f*p.y+.11f*sinf(t+3*p.x);
 float b=.89f*r.x-.35f*r.y+.26f*r.z+.18f*p.x;
 float g=.96f*n.y-.57f*n.x+.62f*p.z+.25f*sinf(3.2f*p.x+1.6f*p.y-.76f*t);
 float h=.83f*n.x+.46f*n.y-.16f*p.x+.13f*sinf(6*g+2*p.y);
 float soft=bell(3.1f*(a-.32f));
 float internal=(.2f+.62f*bell(4*(g+.16f))+.27f*bell(8*(g-.41f))+.6f*bell(4*(h+.45f))+.26f*bell(8*(b-.1f)))*(.4f+.6f*smooth(p.z*1.7f+.46f));
 float light=internal*(.23f+.77f*smooth(1.7f*(a+.58f)))*(.34f+.66f*smooth(abs(h-.14f)*4));
 float white=.16f*soft+.72f*bell(12*(a-.46f))*(.2f+.8f*smooth(b+.58f))+.57f*bell(22*(b+.73f))*(.4f+.6f*smooth(a+.78f))+.55f*bell(29*(a+.83f))+.21f*bell(9*(h-.55f));
 float dispersion=(.22f+.78f*sat(f*2.7f))*(.28f+.72f*smooth(.65f-a));
 float band=b-.66f+.18f*g;
 float d=.017f+.038f*f;
 float red=bell(17*(band+d)),green=bell(17*band),blue=bell(12*(band-1.6f*d));
 float pearl=.3f*bell(23*(g+.52f))*(.5f+.5f*h);
 return {252*sat(.027f*light+.12f*sq(light)+.9f*white+dispersion*(.34f*red+.32f*blue)+pearl),
 252*sat(.023f+.78f*light+.94f*white+.57f*dispersion*green+pearl),
 252*sat(.021f+.60f*light+.97f*white+dispersion*(.24f*green+.74f*blue)+.55f*pearl)};
}
float T,Q,Hinge;
bool Phone;
struct Sample{float z,mask;};
Sample surf(float x,float y){
 float h=Hinge;
 float X=x-.38f+.21f*T,Y=y+.12f-.055f*T;
 float u=X*.91f+Y*.414f,v=(-X*.414f+Y*.91f)*1.24f;
 float r=sqrtf(u*u+v*v+.00001f);
 float a=atan2f(v,u);
 float twist=2.85f*r-1.1f*T;
 float r0=(.064f+.052f*Q+.119f*h)*(1+.17f*cosf(3*a+.84f*T)+.105f*sinf(2*a-T));
 float D=r-r0; if(D<.18f)D=.18f*expf((D-.18f)/ .18f);
 float wave=3*a+3.45f*twist+.53f*cosf(2*a+2*r-.86f*T);
 float crest=sinf(wave);
 float s=D-.075f*crest;
 float z=.47f*sqrtf(max(.00001f,1-expf(-5.3f*max(0.f,D))))-.34f*D
  +.107f*crest+.027f*sinf(2*wave+.8f)+.041f*sinf(14*s+2*a+T)+.075f*cosf(a*2+twist);
 float w=smooth(r/(.19f+.15f*h+.05f*Q));
 return {w*z+(1-w)*(.165f+.28f*u-.23f*v),1};
}
void draw(float t,bool phone){
 T=t;Q=sat(t);Hinge=sat(t-1);Phone=phone;
 const int S=3;
 const int C=780;
 Sample rows[3][C]; V shade[2][C];
 int cols=W/S+2;
 auto row=[&](int j){
 float y=(H*.5f-j*S)/1260;
 for(int i=0;i<cols;i++)rows[(j+3)%3][i]=surf((i*S-W*.5f)/1260,y);
 };
 row(-1);row(0);
 for(int j=0;j<=H/S+1;j++){
 row(j+1);
 auto A=rows[(j+2)%3],B=rows[j%3],D=rows[(j+1)%3];
 auto now=shade[j%2],prev=shade[1-j%2];
 for(int i=0;i<cols-1;i++){
 V n=V{(B[max(0,i-1)].z-B[i+1].z)*(630.f/S),(D[i].z-A[i].z)*(630.f/S),1}.unit();
 V p{(i*S-W*.5f)/1260,(H*.5f-j*S)/1260,B[i].z};
 now[i]=jade(p,n,t)*smooth(B[i].mask*240);
 }
 if(!j)continue;
 for(int m=0;m<S;m++){
 int y=(j-1)*S+m;if(y>=H)break;
 float f=m/float(S);
 RGB*out=img.data()+y*W;
 V a=prev[0]*(1-f)+now[0]*f;
 for(int i=0;i<W/S;i++){
 V b=prev[i+1]*(1-f)+now[i+1]*f;
 V d=(b-a)*(1.f/S);
 for(int k=0;k<S;k++,a=a+d)*out++={(unsigned char)a.x,(unsigned char)a.y,(unsigned char)a.z};
 a=b;
 }}
 }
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
 if(inner||phone)u=min(1.f,u/.966f);
 float t=inner?1+ease(u)+u*powf(1-u,3)*1.12f:phone?2*(ease(u)+1.08f*u*powf(1-u,3)):ease(u/.96);
 draw(t,phone);}
}
