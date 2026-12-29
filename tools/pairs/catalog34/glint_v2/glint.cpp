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
 float c=.49f-.37f*a-.16f*b;
 float f=(k+.30f-.21f*a-.115f*b)/(.62f-.155f*a+.57f*b);
 float z=v-c+.085f*k+.098f*k*k;
 float w=.42f-.087f*a+.19f*b;
 float s=z/w;
 // curved reflection crossing the visible facet of each overlapping scale
 float roll=.21f*b*(1-b)*4-.16f*(1-a);float n=(q+roll-.43f-.59f*s+.13f*s*s);
 float d=sq(n/.44f)+sq(s)+sq(f);
 float shell=sm(2.4f*(1.12f-d));
 float heart=sm(2.8f*(.77f-d));
 float F=bell((d-.84f)*6);
 float foot=sm(38*q)*sm((1-q)*3.2f);
 float lobe=bell(3.2f*(q-.43f));
 float shade=bell(1.14f*f)*bell(.93f*s);
 float z2=(v+.61f-.10f*b-.105f*a-.08f*k)/.38f;
 float f2=(k-.49f+1.01f*b)/.65f;
 float d2=sq((q-.38f+.42f*z2)/.29f)+sq(z2)+sq(f2);
 float echo=sm((1-d2)*2.1f);
 float strip=bell(11*(q-.14f-.045f*s));
 float line=bell(43*(q-.044f));
 float rim=bell(23*(q-.19f+.18f*s));
 float light=bell(1.14f*z)+.38f*bell(1.4f*f);
 float silver=heart*(.09f+.89f*bell(2.57f*(n-.095f)))+.16f*echo+(.06f+.17f*light)*line+.28f*shade*rim+(.025f+.045f*light)*strip;
 float jade=.035f*lobe+.055f*light*strip+.55f*shell+.56f*echo*bell(1.62f*(q-.43f))+.42f*shade*lobe+.22f*light*bell(13*(q-.77f-.15f*z));
 silver+=.31f*bell(17*(q-.12f-.24f*s))*light*sm(1.7f-abs(s));jade+=.12f*bell(7*(q-.21f-.19f*s))*light; float iris=(.26f*F+.14f*bell(6*(d2-.89f)))*sm(3*q-.1f);
 return {(unsigned char)(255*sat(foot*(silver+.037f*jade+.38f*iris))),
 (unsigned char)(255*sat(foot*(.71f*silver+.594f*jade+.21f*iris))),
 (unsigned char)(255*sat(foot*(.77f*silver+.455f*jade+iris)))};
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
 float t=inner?1+sm(u)+.98f*u*sq(1-u):phone?2*(sm(u)+.68f*u*sq(1-u)):sm(u);
 float a=min(1.f,t),b=t-a;if(phone&&abs(t-1)<.27f){b=sq(t-.73f)/1.08f;a=t-b;}
 #pragma omp parallel for num_threads(2)
 for(int y=0;y<H;y++)for(int x=0;x<W;x++)img[y*W+x]=pixel(uv[y*W+x],a,b);
 fwrite(img.data(),3,img.size(),stdout);
 }}
