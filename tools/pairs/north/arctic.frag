
vec3 eyeLayer(vec2 uv,float t,float b){
 vec2 a=(uv-vec2(288.,433.));
 float side=uv.x<624.?1.:-1.;
 if(side<0.)a=vec2(981.-uv.x,uv.y-431.);
 float x=clamp(a.x/95.,-1.,1.);
 float hi=-49.+42.*x*x+14.*x;
 float lo=75.-51.*x*x+28.*x;
 float k=1.-S(.86,1.,abs(x));
 float gap=max(lo-hi,1.);
 float dy=gap*b*.76*k;
 vec2 o=uv;
 float sphereRadius=97.;
 vec2 center=vec2(2.,2.);
 vec2 r=(a-center)/sphereRadius;
 float z=sqrt(max(0.,1.-dot(r,r)));
 vec3 normal=normalize(vec3(r,max(z,.006)));
 vec3 refl=reflect(vec3(0.,0.,-1.),normal);
 float iris=1.-S(.65,.86,length(r));
 vec2 gaze=vec2(6.*(1.-S(.32,.68,t))+1.8*sin(t*4.),-1.6*cos(2.1*t));
 o-=gaze*iris*(1.-b);
 float wide=S(-108.,hi,a.y);
 float lid=hi+dy;
 float lower=lo-gap*b*.24*k;
 float frost=n(uv*.57)*1.4+3.*fb(uv*.093);
 vec3 c=getpic(macroTex,o/vec2(textureSize(macroTex,0)),lod+3.03);
 float shine=0.;
 if(z>0.){
   vec3 tint=vec3(.025,.54,.39);
   float curve=.29*refl.x+.12*sin(refl.x*6.+t*2.7)+.09*sin(2.*t)-.24;
   float y=refl.y-curve;
   float m=fb(vec2(17.*refl.x+t,y*2.));
   shine=bell(y*15.)*(.25+.75*m)+.26*bell((y+.14)*4.)*m;
   c+=tint*shine*iris*.73;
   c+=vec3(.17,.56,.82)*gauss((r-vec2(.014,.48))*vec2(2.,5.))*.19;
   c+=vec3(.57,.84,1.)*gauss((r-vec2(.09+.26*sin(t*2.8),-.2))*vec2(23.,37.));
 }
 float m1=1.-S(lid-3.,lid+3.,a.y-frost);
 float m2=S(lower-3.,lower+3.,a.y+frost);
 if(b>.001&&abs(x)<1.&&a.y<lo+44.&&a.y>hi-100.){
    vec2 eyelid=uv;
    eyelid.y=uv.y-a.y+hi-29.+(a.y-lid)*.67-frost;
    vec3 fur=getpic(macroTex,eyelid/vec2(textureSize(macroTex,0)),lod+3.2);
    float black=1.-S(0.,18.,abs(a.y-lid+4.-frost));
    fur*=.94-.80*black;
    c=mix(c,fur,m1*S(hi-79.,hi+22.,a.y)*S(.0,.30,b)*k);
    vec3 under=getpic(macroTex,(uv+vec2(0.,lo-lower+11.))/vec2(textureSize(macroTex,0)),lod+3.);
    c=mix(c,under,m2*S(lo+36.,lo,a.y)*S(.0,.47,b)*k);
    c*=1.-.91*bell((a.y-lid-frost*.52)/5.)*k*S(.0,.32,b);
 }
 return c;
}
void main(){
 float u=unfold,g=grow,t=1.38*g+2.6*u;
 vec2 p=coord();
 vec2 wh=vec2(textureSize(vista,0));
 vec2 s=src;
 vec2 q=(s-vec2(730.,362.))/vec2(140,173);
 float head=gauss(q);
 vec3 ref=getpic(vista,s/wh,lod);
 float sky=(1.-S(.17,.41,ref.r))*(1.-S(765.,880.,s.y))*(1.-S(1.05,.74,length(q)));
 float wind=fb(s*.043+vec2(2.2*t,-.58*t))-.5;
 float tufts=S(0.,.26,ref.r)*(1.-S(.89,1.,ref.r))*S(.34,1.05,length(q))*(1.-S(822.,940.,s.y));
 vec2 hair=vec2(wind*.84+.28*sin(s.y*.22+t*6.),wind*.49)*tufts;
 s+=hair*2.92;
 vec3 c=getpic(vista,s/wh,lod);
 vec2 cheek=(s-vec2(730,400))/vec2(170,208);
 if(length(cheek)<1.65&&u<.72){
   vec2 st=s*vec2(3.2,.62);
   st.x+=(s.y-354.)*.74*(.3-q.x);
   float hairs=fb(st+wind*.69)-.5;
   c+=.115*hairs*S(1.59,.66,length(cheek))*(1.-S(.31,.72,u))*S(.23,.41,c.g);
 }
 if(sky>.001){
    float ribbon=smoothstep(.04,.27,ref.g-ref.r);
    float shimmer=fb(vec2(s.x*.023+.93*t,s.y*.001+t*.17));
    float rays=fb(vec2(s.x*.093-.86*t,s.y*.002+t*.11));
    c.gb+=sky*ribbon*vec2(.42,.24)*(shimmer-.39+.62*(rays-.5));
    c+=vec3(.1,.77,.59)*sky*pow(ribbon,2.)*pow(rays,4.)*bell((s.y-189.)/230.);
    c+=stars(s*.002,.24)*sky*(.61+.39*sin(t*4.+s.x*.2));
 }
 float ex=1.-S(.035,.156,u);
 float blink=S(1.51,1.61,t)*(1.-S(1.62,1.81,t));
 vec2 faceUV=(s-vec2(687.5,354.5))*8.15+vec2(288.,433.);
 faceUV.y+=(s.x-687.5)*.11;
 vec2 uv=faceUV/vec2(textureSize(macroTex,0));
 float outer=min(min(uv.x,1.-uv.x),min(uv.y,1.-uv.y));
 if(outer>0.){
    float key=S(.002,.158,outer+.018*wind);
    key*=1.-S(.735,1.,uv.y);
    float view=1.-S(.34,.89,u);
    vec3 detail=eyeLayer(faceUV,t,blink);
    float light=1.-.13*S(.23,.49,abs(uv.x-.5));
    detail*=vec3(.918,.946,1.)*light;
    c=mix(c,detail,key*view);
 }
 float breath=S(.57,.94,u)*.61;
 vec2 vapor=(s-vec2(733.,483.))/vec2(154.,75.);
 float mist=fb(vapor*4.+vec2(4.*u,t)+fb(vapor*6.+t));
 float density=gauss((vapor-vec2(-.49,.18))*vec2(1.48,1.4))*(.72+.60*sin(t*3.65));
 c=mix(c,vec3(.839,.967,1.),breath*density*mist*1.59*S(414.,498.,s.y));
 c*=.45+.55*S(.0,.51,g)+.013*sin(t*3.);
 c+=vec3(.013,.105,.17)*bell((p.y+.36)*4.)*ex;
 c*=1.-.27*(1.-u)*S(.36,1.15,length(p));
 finish(grade(c));
}