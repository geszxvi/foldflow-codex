#version 330
uniform vec2 res;
uniform float story;
uniform int scene;
uniform float pixelScale;
out vec4 frag;
const float PI=3.14159265359;
float sat(float v){return clamp(v,0.,1.);}
float sm(float x){x=sat(x);return x*x*(3.-2.*x);}
mat2 rot(float a){float s=sin(a),c=cos(a);return mat2(c,s,-s,c);}
float boxlight(vec3 r,vec3 d,vec2 size,float soft){
 d=normalize(d);vec3 right=normalize(cross(vec3(0,1,0),d));vec3 up=cross(d,right);float z=dot(r,d);
 if(z<=0.)return 0.;vec2 uv=abs(vec2(dot(r,right),dot(r,up))/z);
 vec2 m=1.-smoothstep(size-vec2(soft),size+vec2(soft),uv);return m.x*m.y;
}
float spot(vec3 r,vec3 d,float k){return exp(k*(dot(r,normalize(d))-1.));}
vec3 studio(vec3 r,int mode){
 vec3 c=vec3(.006,.009,.017)+vec3(.14,.16,.20)*pow(sat(r.y*.5+.5),2.);
 c+=vec3(3.2,3.3,3.6)*spot(r,vec3(-.72,.80,.72),10.);
 c+=vec3(1.7,1.8,1.9)*boxlight(r,vec3(-.72,.80,.72),vec2(.48,.16),.15);
 c+=vec3(2.2,2.3,2.5)*spot(r,vec3(.82,.45,.32),16.);
 c+=vec3(1.3,1.4,1.5)*boxlight(r,vec3(.82,.45,.32),vec2(.12,.57),.10);
 c+=vec3(.62,.75,1.05)*spot(r,vec3(-.18,-.78,.52),5.);
 c+=vec3(.025,.25,3.5)*spot(r,vec3(.62,-.13,.77),9.);
 c+=vec3(.015,1.4,2.7)*spot(r,vec3(-.83,-.17,.23),8.);
 c+=vec3(.65,.075,1.55)*spot(r,vec3(.10,.30,.96),13.);
 c+=vec3(2.3,.52,.25)*spot(r,vec3(-.32,.93,-.33),9.)*(mode==2?1.4:.65);
 c+=vec3(.8,.96,1.2)*boxlight(r,vec3(.17,-.37,-.91),vec2(.65,.12),.10);
 c+=vec3(.85,.96,1.25)*spot(r,vec3(.26,.65,-.78),6.);
 return c;
}
vec3 material(vec3 n,float ir,int mode){
 vec3 r=reflect(vec3(0,0,-1),n);float f=pow(1.-sat(n.z),2.4);
 vec3 e=studio(r,mode);
 vec3 film=.69+.31*cos(6.28318*(vec3(.07,.37,.69)+(.45*n.z+.34*r.x+.12*r.y+ir)));
 vec3 c=e*mix(vec3(.88,.94,1.),film,.16+.60*f);
 c+=vec3(.009,.012,.018)+.06*studio(normalize(r+vec3(.065,.025,.02)),mode);
 return c;
}
vec3 lobe(vec2 p,vec2 center,vec2 radius,float a){
 mat2 m=rot(a);vec2 q=m*(p-center)/radius;float w=exp(-2.2*dot(q,q));
 return vec3(w,transpose(m)*(-4.4*w*q/radius));
}
vec3 liquid(vec2 p,float a,float b){
 vec2 scale=vec2(.77+.18*a+.92*b,.82+.16*a+.32*b);
 vec2 q=rot(.14*a-.22*b)*(p-vec2(.012+.015*b,.02-.03*b))/scale;
 vec3 f=lobe(q,vec2(-.025,-.03),vec2(.30,.29),.1);
 f+=lobe(q,vec2(-.20,.12+.045*a),vec2(.25,.13),-.7);
 f+=lobe(q,vec2(.12,.22-.04*b),vec2(.16,.24),.4);
 f+=lobe(q,vec2(.20,-.11+.05*b),vec2(.28,.15),-.55);
 f+=lobe(q,vec2(-.12,-.22),vec2(.17,.18),.2);
 f+=lobe(q,vec2(.07,-.14),vec2(.22,.15),.9);
 f.yz=transpose(rot(.14*a-.22*b))*(f.yz/scale);
 f+=lobe(p,vec2(-.61-.20*b,.56-.08*a),vec2(.23,.115)*(1.+.22*b),.45+.30*b);
 f+=lobe(p,vec2(.75+.10*b,.66-.08*b),vec2(.40,.27),-.53);
 f+=lobe(p,vec2(-.78-.05*b,-.61+.08*b),vec2(.41,.19),.38);
 f+=lobe(p,vec2(.66+.10*b,-.61+.07*a),vec2(.25,.20),-.72);
 f+=lobe(p,vec2(-.23-.13*b,.60+.08*b),vec2(.055,.058),.1);
 f+=lobe(p,vec2(.26+.22*b,-.51-.07*b),vec2(.067,.080),-.35);
 f+=lobe(p,vec2(.29+.29*b,.43+.07*b),vec2(.075,.105),.4);
 f+=lobe(p,vec2(-.34-.18*b,-.38-.12*b),vec2(.060,.044),.2);
 float edge=.26; if(f.x<edge-.018)return vec3(0.);
 float g=max(length(f.yz),.001),aa=1.2*g/pixelScale;
 float mask=smoothstep(edge-aa,edge+aa,f.x);
 float d=max(f.x-edge,.00008);float h=.19/sqrt(d)*exp(-.11*d);
 vec3 n=normalize(vec3(-h*f.yz,1.));
 vec3 c=material(n,.045*sin(10.*q.x+5.*q.y),0);
 float grazing=pow(1.-sat(n.z),3.);
 c+=grazing*vec3(.30,.39,.62)*( .22+.78*sat(n.y+.35));
 c+=pow(grazing,2.)*vec3(.16,.27,.39)*(.5+.5*cos(9.*n.x+6.*n.y));
 vec3 rim=.55+.45*cos(6.28318*(vec3(.03,.37,.70)+.65*n.x+.34*n.y+.6*n.z));
 c+=.28*rim*pow(grazing,2.)*smoothstep(.15,.80,abs(n.x));
 return c*mask;
}
float cloth(vec2 p,float a,float b){
 vec2 q=rot(-.53+.15*b)*p;
 q.x/=1.+.22*b;
 float t=.66*a+.92*b;
 float s=7.6*q.x+3.1*q.y+1.9*sin(3.2*q.y-.75*t)+.85*sin(4.0*q.x+2.3*q.y+.53*t);
 float v=3.6*q.x-4.7*q.y+1.1*sin(3.2*q.x+.71*t);
 return .080*sin(s+.85*sin(v))+.030*sin(2.*s+.55*sin(v)+.5)+.055*sin(v)+.026*sin(8.1*q.y+1.4*sin(q.x*4.)-.9*t);
}
vec3 silk(vec2 p,float a,float b){
 float e=.0016;
 vec2 g=vec2(cloth(p+vec2(e,0),a,b)-cloth(p-vec2(e,0),a,b),cloth(p+vec2(0,e),a,b)-cloth(p-vec2(0,e),a,b))/(2.*e);
 vec3 n=normalize(vec3(-g,1.));
 vec3 c=material(n,0.,1);
 float diffuse=.20+.38*sat(dot(n,normalize(vec3(-.4,.8,.55))));
 c+=vec3(.025,.035,.11)*diffuse;
 c+=vec3(.055,.035,.12)*pow(sat(dot(n,normalize(vec3(.2,.3,1.)))),8.);
 return c;
}
// Parametric 3D twisted ribbon surfaces, analytical normals and depth ordering.
vec3 ribbons(vec2 p,float a,float b){
 vec2 q=rot(-.25+.08*b)*p; q.x+=.10*(1.-b); q.y+=.15-.12*b;
 vec3 color=vec3(0.); float nearest=-100.;
 float t=.45*a+.95*b;
 for(int i=0;i<7;i++){
  float j=float(i)-3.;
  float bottom=-1.12+.025*j,top=.38+.086*j+.24*b;
  if(q.y<bottom||q.y>top)continue;
  float u=(q.y-bottom)/(top-bottom),du=1./(top-bottom);
  float spread=.085+.140*b+.018*a;
  float bend=.27*sin(3.2*u-.85)+.12*sin(5.1*u+.25*j-.55*t);
  float center=j*spread*(.60+.92*u)+bend-.08;
  float dc=j*spread*.92*du+(.27*3.2*cos(3.2*u-.85)+.12*5.1*cos(5.1*u+.25*j-.55*t))*du;
  float width=(.30+.021*j)*( .62+.38*sin(PI*u*.85+.22));
  float dw=(.30+.021*j)*.38*PI*.85*cos(PI*u*.85+.22)*du;
  float theta=1.18*sin(4.0*u+.19*j-.68*t+.10*b);
  float dt=1.18*4.0*cos(4.0*u+.19*j-.68*t+.10*b)*du;
  float cs=cos(theta),sn=sin(theta);
  float proj=width*cs;
  if(abs(proj)<.003)continue;
  float v=(q.x-center)/proj;
  float aa=1.1/pixelScale/max(abs(proj),.003);
  if(abs(v)>1.+aa)continue;
  float rounding=.26*pow(abs(v),4.);
  float alpha=(1.-smoothstep(1.-aa,1.+aa,abs(v)))*smoothstep(0.,.012,1.-u-rounding)*smoothstep(0.,.012,u-.045*pow(abs(v),4.));
  if(alpha<.001)continue;
  float z0=-.075*j+.24*sin(2.8*u+.22*j+.48*t);
  float dz=.24*2.8*cos(2.8*u+.22*j+.48*t)*du;
  float z=z0+width*sn*v+.15*(1.-v*v);
  if(z<nearest)continue;
  vec3 ty=vec3(dc+(dw*cs-width*sn*dt)*v,1.,dz+(dw*sn+width*cs*dt)*v);
  vec3 tv=vec3(proj,0.,width*sn-.30*v);
  vec3 n=normalize(cross(tv,ty));if(n.z<0.)n=-n;
  n.xy=transpose(rot(-.25+.08*b))*n.xy;
  vec3 c=material(n,.055*j,2);
  vec3 film=.58+.42*cos(6.28318*(vec3(.04,.37,.70)+.68*n.z+.38*n.x+.095*j));
  c*=mix(vec3(1.),film,.58);
  c+=vec3(.75,.21,.065)*pow(sat(dot(reflect(vec3(0,0,-1),n),normalize(vec3(-.25,.78,.55)))),18.);
  c*=.77+.23*sm(u*2.);
  c+=vec3(.40,.48,.65)*pow(sat(abs(v)),55.)*(.25+.75*sat(n.z));
  alpha*=smoothstep(bottom,bottom+.004,q.y)*(1.-smoothstep(top-.004,top,q.y));
  color=mix(color,c,alpha);nearest=z;
 }
 return color;
}
void main(){
 vec2 p=(gl_FragCoord.xy-.5*res)/pixelScale;
 float a=sm(story),b=sm(story-1.);
 vec3 c=scene==0?liquid(p,a,b):(scene==1?silk(p,a,b):ribbons(p,a,b));
 c=pow(clamp(1.-exp(-c*1.04),0.,1.),vec3(.83));
 frag=vec4(c,1.);
}
