#include<bits/stdc++.h>
using namespace std;
float sq(float x){return x*x;}
float sat(float x){return min(1.f,max(x,0.f));}
float sm(float x){x=sat(x);return x*x*(3-2*x);}
float bell(float x){return sq(1/(1+x*x));}
struct RGB{unsigned char r,g,b;};
struct Arc{float q,k,v;};
Arc mapArc(float x,float y){
 const float R=3.08f,pitch=.092f;
 float X=R+.76604444f*x-.64278761f*y,Y=.64278761f*x+.76604444f*y;
 float u=(sqrtf(X*X+Y*Y)-R)/pitch+.5f,i=floorf(u);
 return {u-i,i*pitch,R*atan2f(Y,X)};
}
RGB pixel(Arc p,float a,float b){
 float q=p.q,k=p.k,v=p.v;
 float c=.47f-.4f*a-.15f*b;
 float f=(k+.24f-.18f*a-.08f*b)/(.62f-.06f*a+.54f*b);
 float z=v-c+.055f*k+.025f*k*k;
 float w=.42f-.075f*a+.105f*b;
 float s=z/w;
 float n=q-.435f-.46f*s;
 float d=sq(n/.43f)+sq(s)+sq(f);
 float shell=sm(1.35f*(1.34f-d));
 float heart=sm(1.75f*(.93f-d));
 float foot=sm(32*q)*sm((1-q)*3.2f);
 float lobe=bell(3.2f*(q-.43f));
 float shade=bell(.86f*f)*bell(.8f*s);
 float strip=bell(11*(q-.14f-.045f*s));
 float line=bell(43*(q-.044f));
 float light=bell(.68f*z)*bell(.6f*f);
 float silver=(.075f+.22f*light)*line+(.022f+.065f*light)*strip;
 float jade=.065f*lobe+.055f*light*strip+.76f*shell+.42f*shade*lobe+.12f*light*bell(13*(q-.77f-.15f*z));
 float iris=.13f*shell*sm(3*q-.1f);
 float band=n+.10f*s;
 float mask=sm((1.13f-d)*1.48f);
 float G=jade*(1-.83f*mask);
 float width=.19f+.055f*mask;
 float shift=.065f+.044f*mask;
 float spec=silver*(1-.86f*mask);
 auto lightBand=[&](float x){ return mask*(.23f*heart+.61f*bell(x/width));};
 float red=lightBand(band-shift)+.09f*mask*bell((band+.18f)/.11f);
 float green=lightBand(band);
 float blue=lightBand(band+shift)+.095f*mask*bell((band-.21f)/.19f);
 return {(unsigned char)(255*sat(foot*(spec+.037f*G+.32f*iris+red))),
 (unsigned char)(255*sat(foot*(.72f*spec+.605f*G+.21f*iris+green))),
 (unsigned char)(255*sat(foot*(.85f*spec+.452f*G+iris+blue)))};
}
int main(int argc,char**argv){
 string role=argv[1];bool inner=role=="inner",phone=role=="phone";
 int W=inner?2256:1080,H=inner?2504:2520;
 int N=inner?210:phone?330:120;
 vector<RGB> img(W*H);
 vector<Arc> uv(W*H);for(int y=0;y<H;y++)for(int x=0;x<W;x++)uv[y*W+x]=mapArc((x-W*.5f)/1260,(H*.5f-y)/1260);
 for(int i=0;i<N;i++){
 if(argc>2&&i!=atoi(argv[2]))continue;
 float u=sat(i/float(N-1)/.94f);
 float t=inner?1+sm(u)+1.94f*u*sq(1-u):phone?2*(sm(u)+.68f*u*sq(1-u)):sm(u)+.85f*u*sq(1-u);
 float a=min(1.f,t),b=t-a;if(phone&&abs(t-1)<.27f){b=sq(t-.73f)/1.08f;a=t-b;}
 #pragma omp parallel for num_threads(2)
 for(int y=0;y<H;y++)for(int x=0;x<W;x++)img[y*W+x]=pixel(uv[y*W+x],a,b);
 fwrite(img.data(),3,img.size(),stdout);
 }}
