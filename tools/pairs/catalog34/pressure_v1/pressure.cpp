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
float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;}
float len(float x,float y){return sqrtf(x*x+y*y);}
float smin(float a,float b,float k){return min(a,b)-.25f*k*sq(max(0.f,1-abs(a-b)/k));}
int mode; float t;
using H=void*;
struct alignas(16) Ray{V o;float near;V d;float time,far;unsigned mask,id,flags;V ng;float u,v;unsigned prim,geom,extra[16];};
extern "C"{
H rtcNewDevice(const char*);H rtcNewScene(H);H rtcNewGeometry(H,int);H rtcSetNewGeometryBuffer(H,int,int,int,size_t,size_t);
void rtcCommitGeometry(H);unsigned rtcAttachGeometry(H,H);void rtcCommitScene(H);void rtcIntersect1(H,Ray*,void*);void rtcReleaseGeometry(H);void rtcReleaseScene(H);
}
H dev=rtcNewDevice("threads=2"),scene;
struct Tri{int a,b,c;};
vector<V>P,N;vector<Tri>F;
thread_local V hitNormal;
bool hit(V &p,V d,float side){
 Ray r{p,.00002f,d,0,10,~0u};r.geom=~0u;
 rtcIntersect1(scene,&r,nullptr);if(r.geom==~0u)return false;
 auto f=F[r.prim];hitNormal=(N[f.a]*(1-r.u-r.v)+N[f.b]*r.u+N[f.c]*r.v).unit();
 if(dot(hitNormal,d)*side>0)hitNormal=hitNormal*(-1);
 p=p+d*r.far;return true;
}
V normal(V){return hitNormal;}
float swing;
V path(float a){
 float b=a+.14f*sinf(a+t);
 return V{.21f*(sinf(b)+2*sinf(2*b)),.21f*(cosf(b)-2*cosf(2*b)),.217f*sinf(3*b)}.rot(.36f+.83f*t+.46f*swing).roll(.12f+.25f*t+.31f*swing);
}
V knot(float a,float b){
 V p=path(a),q=(path(a+.002f)-path(a-.002f)).unit(),u=q.cross(V{0,0,1}).unit(),v=q.cross(u);
 float r=.139f*(1+.085f*cosf(3*b+9*a-2*t-swing)+.045f*sinf(2*b+7*a-3*t)+.06f*cosf(4*a+t));
 p=p+(u*cosf(b)+v*sinf(b))*r;
 float phi=-.52f+.72f*t+.24f*swing; p=V{p.x*cosf(phi)-p.z*sinf(phi),p.y,p.z*cosf(phi)+p.x*sinf(phi)};p.x*=.512f+.526f*t+.045f*swing;
 p.y*=1.13f-.09f*t;
 return p;
}
V C[]={{-.48f,.65f,.43f},{.4f,.91f,.41f},{.32f,-.04f,.48f},{-.54f,-.31f,.42f},{.08f,-1,.46f},{.91f,-.66f,.43f}};
V cell(V b,float a,float l){
 float X=cosf(l)*cosf(a),Y=cosf(l)*sinf(a),Z=sinf(l),lo=0,hi=1.6f;
 float planes[5],rates[5];int j=0;
 for(auto m:C)if(m.x!=b.x){float h=len(m.x-b.x,m.y-b.y);planes[j]=-.5f*h;rates[j++]=(X*(m.x-b.x)+Y*(m.y-b.y))/h;}
 float slope=len(.72f*cosf(l),1.36f*Z);
 for(int k=0;k<19;k++){
 float r=(lo+hi)*.5f,edge=-2;
 for(int i=0;i<5;i++)edge=-smin(-edge,-planes[i]-r*rates[i],.24f);
 if(smin(.62f-r*slope,-edge-.011f,.24f)>0)lo=r;else hi=r;
 }
 float u=b.x+lo*X,v=b.y+lo*Y;
 float z=lo*Z*(.68f+.28f*t)-.105f*sinf(4*u+2*v+t)-.021f*cosf(8*u-6*v)-.055f*cosf(5*v-3*u)+.08f*b.x+(b.z-.445f)*2;
 float x=u,y=v;
 for(int i=0;i<8;i++){
 float A=3*y+t,B=4*x-2*y+z,D=4*x+t;
 float f=x+.19f*sinf(A)-.21f*y+.065f*sinf(B)-u,g=y+.13f*sinf(D)+.17f*x-v;
 float k=1+.26f*cosf(B),m=.57f*cosf(A)-.21f-.13f*cosf(B),n=.52f*cosf(D)+.17f;
 x-=(f-m*g)/(k-m*n);y-=(k*g-n*f)/(k-m*n);
 }
 return {x*(1+.46f*t),y,z};
}
void build(){
 P.clear();N.clear();F.clear();
 int M=mode?160:560,L=mode?96:88;
 for(int c=0;c<(mode?6:1);c++){
 int off=P.size();
 auto idx=[&](int i,int j){return off+((i+M)%M)*L+(mode?clamp(j,0,L-1):(j+L)%L);};
 for(int i=0;i<M;i++)for(int j=0;j<L;j++){
 float a=tau*i/M;
 P.push_back(mode?cell(C[c],a,(j/float(L-1)-.5f)*tau*.5f):knot(a,tau*j/L));
 }
 for(int i=0;i<M;i++)for(int j=0;j<L;j++){
 int k=idx(i,j),l=idx(i+1,j),m=idx(i,j+1),n=idx(i+1,j+1);
 int s=mode?clamp(j,1,L-2):j;
 N.push_back((P[idx(i+1,s)]-P[idx(i-1,s)]).cross(P[idx(i,s+1)]-P[idx(i,s-1)]).unit());
 if(!mode||j<L-1){F.push_back({k,l,m});F.push_back({l,n,m});}
 }}
 scene=rtcNewScene(dev);H g=rtcNewGeometry(dev,0);
 memcpy(rtcSetNewGeometryBuffer(g,1,0,0x9003,12,P.size()),P.data(),12*P.size());
 memcpy(rtcSetNewGeometryBuffer(g,0,0,0x5003,12,F.size()),F.data(),12*F.size());
 rtcCommitGeometry(g);rtcAttachGeometry(scene,g);rtcReleaseGeometry(g);rtcCommitScene(scene);
}
V env(V p,V d){
 float a=.86f*d.x+.41f*d.y+.21f*d.z+.13f*p.y;
 float b=.88f*d.y-.41f*d.x+.21f*p.x-.15f*d.z;
 float l=.001f+.055f*bell(4*(a+.28f))+.28f*bell(7*(b-.48f))+
 4.1f*bell(13*(a-.62f))*(.12f+.88f*smooth(b+.59f))+2.6f*bell(33*(a+.74f))+
 3.2f*bell(18*(b+.68f))*smooth(.55f-a)+1.4f*bell(43*(b-.22f))*smooth(a+.55f);
 return V{.91f,1,1}*l;
}
V mul(V a,V b){return {a.x*b.x,a.y*b.y,a.z*b.z};}
V render(float x,float y){
 V p{x,y,1.35f},d{0,0,-1};
 if(!hit(p,d,1))return {};
 float depth=p.z;V n=normal(p);float c=sat(n.z);
 V r=d+n*(2*c);
 V col=env(p,r)*(.092f+.65f*powf(1-c,4));
 float a=r.x-.46f*r.y+.31f*r.z+.45f*p.y;
 float mask=(.077f+.69f*sq(1-c))*smooth(.86f-r.y);
 col=col+V{.55f*bell(13*(a+.61f))+.34f*bell(11*(a+.8f)),.8f*bell(12*(a+.68f)),2.2f*bell(10*(a+.78f))}*mask;
 float B=.88f*r.y-.41f*r.x+.21f*p.x-.15f*r.z; col=col+V{.88f,1,1}*(.6f*bell(48*(B-.57f))+.25f*bell(27*(a-.29f))*smooth(1-r.y)); float eta=.68f;
 d=d*eta+n*(eta*c-sqrtf(1-eta*eta*(1-c*c)));
 V tr{.92f,.92f,.92f};
 for(int i=0;i<5;i++){
 V q=p;p=p+d*.0012f-n*.00052f;
 if(!hit(p,d,-1))break;
 float l=sqrtf(dot(p-q,p-q))*(mode?1.26f:3.85f);
 tr=mul(tr,V{expf(-7.6f*l),expf(-.96f*l),expf(-1.39f*l)});
 col=col+mul(tr,V{.0002f,.007f,.004f});
 n=normal(p); c=sat(dot(n,d));
 col=col+mul(tr,V{.002f,.155f,.116f})*(.09f+bell(4*(n.x-.27f*n.y+.3f))+bell(9*(n.y+.6f))); float k=1-2.16f*(1-c*c);
 if(k>0){
 V e=d*1.47f+n*(sqrtf(k)-1.47f*c);
 float f=.055f+.89f*powf(1-sqrtf(k),5);
 V s=env(p,e);
 float shift=.008f/(.19f+sqrtf(k));
 s.x=env(p,e+(e-n)*shift).x;s.z=env(p,e-(e-n)*shift).z;
 col=col+mul(tr,s)*(1-f);tr=tr*f;
 if(tr.y<.042f)break;
 }else tr=tr*.86f;
 d=d-n*(2*c);
 }
 return mul(col,V{.85f,1.08f,1.f})*(mode?.37f+.76f*smooth((depth+.08f)*2):.19f+1.01f*smooth((depth+.26f)*1.95f));
}
int main(int argc,char**argv){
 mode=1;string role=argv[1];bool inner=role=="inner",phone=role=="phone";
 int W=inner?2256:1080,H=inner?2504:2520;
 int frames=inner?210:phone?330:120;
 vector<unsigned char> data(W*H*3);
 for(int i=0;i<frames;i++){
 if(argc>2 && atoi(argv[2])!=i) continue;
 float u=sat(i/float(frames-1)/.953f);
 t=inner?smooth(u)+.62f*u*sq(1-u)*(1-u):phone?-.29f+1.29f*(smooth(u)+.31f*u*sq(1-u)):-.29f*(1-smooth(u));
 build();
 if(!inner && !phone){
 #pragma omp parallel for schedule(dynamic,4) num_threads(2)
 for(int y=0;y<H;y++)for(int x=0;x<W;x++){
 V v=render((2*x+1-W)/2520.f,(H-2*y-1)/2520.f);
 int j=(y*W+x)*3;
 for(float a:{v.x,v.y,v.z})data[j++]=255*powf(a/(a+.38f),.74f);
 }
 }else{
 // Native-pixel adaptive shading. Subdivide curved regions and trace every
 // pixel on strong edges. Trace silhouettes and highlights in detail.
 #pragma omp parallel for schedule(dynamic,1) num_threads(2)
 for(int y=0;y<H;y+=8)for(int x=0;x<W;x+=8){
 V buf[9][9];bool have[9][9]={};
 auto sample=[&](int i,int j){
 if(!have[j][i]){
 V v=render((2*(x+i)+1-W)/2520.f,(H-2*(y+j)-1)/2520.f);
 auto enc=[](float a){return 255*powf(a/(a+.38f),.74f);};
 buf[j][i]={enc(v.x),enc(v.y),enc(v.z)};have[j][i]=true;
 }
 return buf[j][i];
 };
 auto store=[&](int i,int j,V v){
 int o=3*((y+j)*W+x+i);
 data[o]=v.x;data[o+1]=v.y;data[o+2]=v.z;
 };
 auto err=[](V a){return max({fabsf(a.x),fabsf(a.y),fabsf(a.z)});};
 auto tile=[&](auto &self,int i,int j,int h)->void{
 V a=sample(i,j),b=sample(i+h,j),c=sample(i,j+h),d=sample(i+h,j+h);
 int m=h/2;
 V center=sample(i+m,j+m);
 float range=max({err(a-center),err(b-center),err(c-center),err(d-center)});
 bool flat=range<19 && err(center-(a+b+c+d)*.25f)<1.55f;
 if(flat && h>2)flat=err(sample(i+m,j)-(a+b)*.5f)<1.8f &&
 err(sample(i+m,j+h)-(c+d)*.5f)<1.8f && err(sample(i,j+m)-(a+c)*.5f)<1.8f && err(sample(i+h,j+m)-(b+d)*.5f)<1.8f;
 if(!flat){
 if(h==2){
 store(i,j,a);store(i+1,j,sample(i+1,j));store(i,j+1,sample(i,j+1));store(i+1,j+1,center);return;
 }
 for(int z=0;z<h;z+=m)for(int w=0;w<h;w+=m)self(self,i+w,j+z,m);
 return;
 }
 for(int z=0;z<h;z++){
 float f=float(z)/h;V p=a*(1-f)+c*f,delta=(b*(1-f)+d*f-p)*(1.f/h);
 for(int w=0;w<h;w++)store(i+w,j+z,p+delta*w);
 }
 };
 tile(tile,0,0,8);
 }
 }
 rtcReleaseScene(scene);
 fwrite(data.data(),1,data.size(),stdout);
 if(i%20==0)cerr<<role<<" "<<i<<endl;
 }}
