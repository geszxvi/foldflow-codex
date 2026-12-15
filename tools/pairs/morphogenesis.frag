#version 430
// A single continuous solid. Smooth intersection with a growing ball
// makes the blind pores open into the connected channels of a gyroid.
uniform vec2 size;
uniform float grow,unfold;
out vec4 result;
float g,f,k,radius,iso;
mat2 roll,tilt,yaw;
mat2 spin(float a){float c=cos(a),s=sin(a);return mat2(c,s,-s,c);}
void setup(){
 g=grow; f=unfold;
 k=4.62-.53*f;
 radius=1.+2.1*f;
 iso=mix(-1.91,-1.16,g)+1.53*(1.-pow(1.-f,2.4));
 roll=spin(-.54+.7*g+1.05*f);
 tilt=spin(.24-.77*g+.38*f);
 yaw=spin(-.29+.48*g+.72*f);
}
float field(vec3 p){
 float a=length(p)-radius;
 vec3 q=p;
 q.xy=roll*q.xy;
 q.yz=tilt*q.yz;
 q.xz=yaw*q.xz;
 q*=k;
 q.xy=spin(.13*q.z*f)*q.xy;
 q+=vec3(.29,.55,-.26)+f*vec3(.3,-.48,.29);
 float gy=dot(sin(q),cos(q.yzx));
 float b=(iso-gy)/(1.78*k);
 float h=max(.172-abs(a-b),0.);
 return max(a,b)+h*h*(.25/.172);
}
vec3 normalAt(vec3 p){
 vec2 e=vec2(.00045,0);
 return normalize(vec3(field(p+e.xyy)-field(p-e.xyy),field(p+e.yxy)-field(p-e.yxy),field(p+e.yyx)-field(p-e.yyx)));
}
float band(float x,float s){return exp(-abs(x)/s);}
float strip(float x,float s){return 1.-smoothstep(.0,s,abs(x));}
vec3 studio(vec3 r,vec3 p){
 vec3 d=normalize(r+.095*p);
 d.xy=spin(-.22+.26*g-.33*f)*d.xy;
 float x=d.x,y=d.y,z=d.z;
 float a=y+.21*x-.12*z;
 float b=x-.26*y+.11*z;
 vec3 ice=vec3(.50,.73,1.), pearl=vec3(.89,.97,1.), blue=vec3(.024,.135,.77),cu=vec3(1.,.345,.117);
 vec3 c=vec3(.004,.006,.014)+ice*.016*max(y,0.);
 float m=smoothstep(-.44,.55,z);
 c+=pearl*(1.9*band(a-.64,.126)+.52*strip(a-.46,.205)+1.45*strip(a-.45,.027))*m;
 c+=ice*(1.7*band(b+.8,.107)+.83*strip(b+.73,.132))*smoothstep(-.69,.55,y+.31*z);
 c+=blue*(1.23*band(b+.55,.114)+.21*band(a+.64,.23))*(.2+.8*m);
 c+=pearl*1.12*strip(b+.625,.027)*m;
 c+=blue*1.06*band(a+.71,.158)*smoothstep(-.5,.4,-z);
 c+=ice*(1.28*band(a+.89,.06)+1.4*strip(y-.22*x+.76,.042))*smoothstep(-.65,.55,-x);
 c+=cu*(1.62*band(b-.88,.075)+.65*strip(b-.86,.135))*smoothstep(-.57,.55,y);
 c+=vec3(1.,.82,.69)*2.1*strip(b-.82,.028)*smoothstep(-.36,.41,y);
 c+=ice*.86*band(x+.55*y-.84,.085)*smoothstep(-.2,.25,-y);
 c+=pearl*.60*band(z+.74,.104);
 return c;
}
vec3 sampleMetal(vec2 uv){
 uv.y+=.078*(1.-f);
 vec3 eye=vec3(0,0,6.6);
 vec3 ray=normalize(vec3(uv*mix(3.13,2.53,f+.22*sin(3.141593*f)),-6.6));
 float d0=dot(eye,ray);
 float disc=d0*d0-dot(eye,eye)+radius*radius;
 if(disc<=0.)return vec3(0);
 float t=-d0-sqrt(disc),end=-d0+sqrt(disc);
 vec3 p;
 bool ok=false;
 for(int i=0;i<190;++i){
  p=eye+t*ray;
  float d=field(p);
  if(d<.000105){ok=true;break;}
  t+=d*.76;
  if(t>end)break;
 }
 if(!ok)return vec3(0);
 vec3 n=normalAt(p),r=reflect(ray,n);
 float ao=clamp(.24+.20*field(p+.064*n)/.064+.34*field(p+.19*n)/.19+.23*field(p+.43*n)/.43,.045,1.);
 float vis=1.;
 for(int i=1;i<=7;i++){
  float s=.029*float(i*i);
  vis=min(vis,clamp(7.*field(p+r*s)/s,0.,1.));
 }
 float rim=pow(1.-clamp(dot(n,-ray),0.,1.),3.);
 vec3 c=studio(r,p);
 c*=mix(.27,1.,vis)*ao;
 c+=ao*rim*vec3(.22,.38,.72);
 c+=vec3(.023,.055,.16)*(.5+.5*n.y)*ao;
 float depth=max(0.,radius-p.z);
 c*=exp(-depth*mix(.79,1.10,f));
 c*=1.-.86*smoothstep(.22,1.,uv.y);
 return c;
}
void main(){
 setup();
 vec2 xy=gl_FragCoord.xy-.5*size;
 vec2 e=vec2(.125,.375);
 vec3 c=vec3(0);
 for(int i=0;i<4;i++){
  c+=sampleMetal((xy+e)*vec2(1.,-1.)/1260.);
  e=vec2(e.y,-e.x);
 }
 c=pow(1.-exp(-.322*c),vec3(.60));
 float d=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5;
 result=vec4(clamp(c+d/255.,0.,1.),1.);
}