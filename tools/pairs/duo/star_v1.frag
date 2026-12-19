
uniform sampler2D imageStar,trees;
const vec3 gold=vec3(1.,.51,.115);
vec3 flake(vec2 p,float t,float level,vec2 cell){
 float k=level;
 float freq=3.+k*k*1.22;
 vec2 v=rot(k*2.7)*(p+vec2(.042,.083)*t/(.61+k*.16))*freq+12.17*k;
 vec4 h=texelFetch(randTex,ivec2(floor(v)+cell)&1023,0);
 vec2 d=(fract(v)-cell-.5-(h.xy-.5)*.72)/freq;
 float r=length(d);
 float sigma=.070*exp(-k*.67)*(.53+.81*h.y);
 float f=r/sigma;
 float glow=.52+.45*sin(t*3.+h.z*50.);
 vec3 col=mix(vec3(.058,.30,.195),gold,S(.20,.51,h.x));
 float v0=.79*power(h.w,4.)*glow;
 float spark=power(sin(9.*t+h.x*211.),24.)*power(h.w,4.);
 if(k>4.)return mix(vec3(1.),gold,h.z)*exp(-f*f)*(.01+v0*.42+spark*1.9);
 return col*(v0*.51*(S(1.09,.86,f)*.75+.76*exp(-f*.82)+.23*exp(-abs(f-.89)*14.)));
}
float twinkle(vec2 d,float s){
 d=rot(.21)*d/s;
 return 3.*exp(-length(d)*50.)+exp(-abs(d.x)*12.-abs(d.y)*316.)+exp(-abs(d.x)*299.-abs(d.y)*7.);
}
void main(){
 vec2 p=coord();
 float u=unfold,g=grow,t=g+u*1.93;
 float m=size.x<1400.?u:0.;
 vec2 v=p*(.825+.15*g-.15*u)+vec2(.07*g-.05,.055*t-.1);
 vec3 c=vec3(.001,.008,.006)*(.6+1.6*fb(v*4.));
 for(int i=0;i<3;i++){
    vec2 h=v*(1.-.12*i)+vec2(.06*i*sin(t*.71),.05*i);
    vec4 leaf=textureLod(trees,.5+h/2.52,2.1+1.35*i);
    c=c*(1.-leaf.a)+leaf.rgb*vec3(.48,1.67,.66);
 }
 for(int j=0;j<9;j++){
   int h=j>4?0:1;
   for(int a=-h;a<=h;a++)for(int b=-h;b<=h;b++)
     c+=flake(p*(.88+.12*g-.103*u),t,float(j),vec2(a,b));
 }
 c*=.39+.61*S(.38,.93,length(p));
 c*=.93-.54*S(.65,1.3,length(p));
 float flash=exp(-pow(abs(u-.49)*10.,2.));
 float rad=length(p);
 c+=vec3(.65,.29,.05)*exp(-rad*4.)*(.053+.61*flash);
 vec2 uv=gl_FragCoord.xy/size;
 vec4 hero=textureLod(imageStar,uv,0);
 c=c*(1.-hero.a)+hero.rgb;
 for(int k=0;k<6;k++){
   float angle=float(k)*1.047+u*.44+.21;
   float a=atan(p.y,p.x);
   float phase=sin(a-angle+.95*rad-.54*u);
   float ar=rad-.21-.70*u+.03*sin(a*5.+t);
   vec2 path=vec2(phase,ar);
   if(dot(vec2(cos(angle),sin(angle)),p)<0.)continue;
   c+=gold*.07*exp(-abs(path.x)*17.-abs(ar)*8.)*sin(u*pi);
 }
 for(int j=0;j<4;j++){
    float k=float(j);
    vec2 h=rot(k*1.61-.97*u)*(p-vec2(-.024*g*(1.-u),.045-.043*u));
    float theta=atan(h.y,h.x);
    float r=length(h);
    float phase=.14+u*.84-m*.37+.032*k;
    vec2 a=vec2(theta, (r-phase+.04*sin(theta*4.+k*3.)));
    vec2 st=a*vec2(39.,92.);
    vec4 rnd=texelFetch(randTex,ivec2(floor(st))&1023,0);
    float f=length(fract(st)-.5-(rnd.xy-.5)*.8);
    float strength=exp(-abs(a.y)*24.-abs(theta)*1.44)*sin(u*pi);
    c+=gold*strength*exp(-f*f*18.)*power(rnd.z,5.)*4.8;
 }
 float yaw=1.19-1.48*g+1.30*sin(pi*u)+.36*u;
 float tilt=.26*(1.-g)-.054+.17*sin(6.283*u);
 float roll=.14*(1.-g)-.088*sin(6.283*u)*sin(pi*u);
 float L=.414+.351*u-.34*m+1.19*(1.-g)*(1.-g);
 for(int j=0;j<7;j++){
    float k=float(j);
    float event=(j==0?.21:j==1?.76:1.04+(k-2.)*.224);
    float shine=exp(-pow(abs(g+u-event)*(j<2?11.:17.),2.));
    float ang=k*2.35619-.785398;
    vec3 pos=vec3(vec2(cos(ang),sin(ang))*(j==0?.172:j==3?.231:.52),j==0?.179:j==3?.155:.086);
    pos.xz=rot(yaw)*pos.xz;
    pos.yz=rot(tilt)*pos.yz;
    pos.xy=rot(roll)*pos.xy;
    pos*=L;
    vec2 gpos=(pos.xy+vec2(-.024*g*(1.-u),.045-.043*u))/(1.-.21*pos.z);
    c+=vec3(1.,.76,.39)*twinkle(rot(k*.63)*(p-gpos),1.46)*shine*1.77;
 }
 c+=vec3(1.,.58,.22)*twinkle(p-vec2(.01,-.02),2.)*flash;
 outColor=vec4(clamp(c,0.,20.),1.);
}
