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
struct Section{
 float edge[3],wave[3],rise[3],tilt[3];
};
void draw(float t,bool phone){
 fill(img.begin(),img.end(),RGB{});
 float h=smooth(t-1),wide=phone?.32f*h:h,drift=t*.94f;
 #pragma omp parallel for schedule(static) num_threads(2)
 for(int j=0;j<H;j++){
 V row[2256]={};
 for(float sign:{-1.f,1.f}){
 auto shape=[&](float y){
 Section m;
 float mid=(.14f+.145f*wide)*sinf(3.88f*y-drift+.3f)+(.076f+.13f*wide)*y+.04f*sinf(6.6f*y-.7f*drift+.8f);
 float gap=(.104f+.024f*t+.10f*wide-.03f*h*phone)*(1+.39f*sinf(4.5f*y+1.23f*drift+.35f)+.115f*cosf(7.5f*y-drift));
 m.edge[0]=mid*sign+gap;
 for(int k=0;k<3;k++){
 float p=y*(3.28f+k*.52f)+sign*(1.9f+k*.77f)-drift*(1.28f-.2f*k);
 if(k>0)m.edge[k]=m.edge[k-1]+(.046f+.017f*t+.142f*wide)*(1.08f+.73f*cosf(p+1.66f*k)+.21f*sinf(2*p));
 m.wave[k]=.8f*sinf(p+2.7f)+.47f*cosf(p*.72f+1.8f*k);
 m.rise[k]=.095f+.041f*sinf(p+.55f);
 m.tilt[k]=.055f*sinf(p*.81f+1.2f*k);
 }
 return m;
 };
 for(float off:{-.25f,.25f}){
 float y=(H*.5f-j+off)/1260;
 Section a=shape(y+1.f/1260);
 Section b=shape(y),c=shape(y-1.f/1260);
 for(int k=0;k<3;k++){
 float edge=b.edge[k],end=k<2?b.edge[k+1]:W/2520.f;
 float boundary=end; end=min(end,W/2520.f);
 if(end<=edge)continue;
 float slope=630*(a.edge[k]-c.edge[k]);
 float wave=b.wave[k],dw=630*(a.wave[k]-c.wave[k]);
 float height=b.rise[k],dh=630*(a.rise[k]-c.rise[k]);
 float tilt=b.tilt[k],dt=630*(a.tilt[k]-c.tilt[k]);
 float scale=k==2?.29f:k==1?.178f:.145f;
 float amp=k==2?.049f:k==1?.035f:.029f;
 float ambient=k==2?1.f:k==1?.84f:.71f;
 auto shade=[&](float d){
 float u=max(0.f,d)/scale,root=sqrtf(u+.000001f),f=root/(1+root);
 float phase=3.45f*u+wave+sign*k*.75f;
 float sn=sinf(phase),cs=cosf(phase);
 float z=height*f*3+tilt+amp*f*sn;
 float dx=((height*3+amp*sn)*.5f/(root*sq(1+root))+amp*f*3.45f*cs)/scale;
 float dy=dh*f*3+dt+amp*f*cs*dw-slope*dx;
 V n=V{-dx*sign,-dy,1}.unit();
 float ao=k==2?1.f:.25f+.75f*smooth((boundary-edge-d)/(.045f+.04f*wide));
 return glass({sign*(edge+d),y,z+.29f*(k-2)},n,t)*(ambient*ao);
 };
 // Integrate the exact horizontal overlap of every layer at two vertical subpixels.
 float left=edge*1260, right=end*1260;
 int start=max(-W/2,int(floorf(left))),stop=min(W/2,int(ceilf(right)));
 for(int v=start;v<stop;v++){
 float l=max(float(v),left),r=min(float(v+1),right);
 int x=sign>0?W/2+v:W/2-1-v;
 float d=((l+r)*.5f-left)/1260;
 V col;
 if(d<.016f){
 float q=(r-l)/5040;
 col=(shade(d-q)+shade(d+q))*.5f;
 }else col=shade(d);
 row[x]=row[x]+col*((r-l)*.5f);
 }
 }
 }}
 for(int x=0;x<W;x++){
 V c=row[x];
 img[j*W+x]={(unsigned char)(c.x+.5f),(unsigned char)(c.y+.5f),(unsigned char)(c.z+.5f)};
 }
 }
 fwrite(img.data(),3,img.size(),stdout);
}
int main(int argc,char**argv){
 string role=argv[1];bool inner=role=="inner",phone=role=="phone";
 W=inner?2256:1080;H=inner?2504:2520;
 int n=inner?210:phone?330:120;
 img.resize(W*H);
 for(int i=0;i<n;i++){
 if(argc>2&&i!=atoi(argv[2]))continue;
 float u=i/float(n-1);
 if(inner||phone)u=min(1.f,u/.966f);
 float t=inner?1+ease(u)+u*powf(1-u,3)*1.12f:phone?2*(ease(u)+1.08f*u*powf(1-u,3)):ease(u/.96)+.95f*sat(u/.96f)*powf(1-sat(u/.96f),3);
 draw(t,phone);}
}
