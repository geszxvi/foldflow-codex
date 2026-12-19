
uniform sampler2D town,alps;
uniform vec3 camera,aim;
uniform float lens,carx;
vec3 forward,right,up;
float t;
vec2 project(vec3 w){
 vec3 d=w-camera;
 return lens*vec2(dot(d,right),-dot(d,up))/dot(forward,d);
}
vec3 sky(vec3 d){
 float y=d.y,a=atan(d.x,-d.z);
 vec2 p=vec2(a,y);
 vec3 c;
 #ifdef RAIL
 float x=exp(-abs(a-.06)*2.);
 c=mix(vec3(.013,.031,.091),vec3(.153,.13,.21),exp(-abs(y)*5.));
 c+=vec3(.65,.139,.034)*x*exp(-abs(y-.12)*9.);
 float cloud=fb(p*vec2(4.,22.)+t*.13);
 c*=.81+.24*cloud;
 c+=vec3(.16,.18,.23)*pow(cloud,3.);
 #else
 c=vec3(.0013,.007,.033)+vec3(.011,.102,.136)*exp(-abs(y-.027)*6.);
 c+=vec3(.18,.274,.65)*power(fb(p*6.),4.)*.22;
 for(int i=0;i<3;i++){
    float s=float(i);
    float h=a*3.8+.51*t+.18*sin(y*5.+t)+s*1.72;
    float f=.123+.18*s+.134*sin(1.7*h+t)+.064*cos(h*3.38+1.79*t)+.046*fb(vec2(7.*h,s)+t*.13);
    float u=y-f;
    float rise=S(-.033,.048,u);
    float bands=.16+.64*fb(vec2(h*14.+y*4.4-t*.73,14.+s))+.24*n(vec2(h*105.+y*24.,.41));
    float brightness=exp(-abs(u)*6.7)*bands*rise*(.65+.55*cos(h+t));
    c+=mix(vec3(.009,.764,.46),vec3(.36,.055,.68),S(.026,.29,u))*brightness;
 }
 #endif
 vec3 star=stars(p*2.,1.61);
 c+=star*star*S(.01,.29,y);
 vec4 m=texture(alps,vec2((a-.12)/3.6+.39,(y*1.31+.19)/.79));
 if(m.w<.9 && y<.225){
    for(int j=1;j<=6;j++){
       vec4 near=textureLod(alps,vec2((a-.12)/3.6+.39,(y*1.31+.19+.009*float(j))/.79),1.);
       if(near.w>.91){m=near;break;}
    }
 }
 if(m.w>.05 && y<.42){
    #ifdef RAIL
    vec3 hill=m.x*(vec3(.039,.071,.149)+m.y*vec3(.49,.172,.074)*S(.032,.33,y));
    #else
    vec3 hill=m.x*(vec3(.017,.046,.094)+m.y*vec3(.122,.196,.256));
    #endif
    hill=mix(hill,vec3(.096,.153,.245),.072+.54*m.z+.34*exp(-abs(y)*18.));
    c=mix(c,hill,m.w);
 }
 return c;
}
vec3 snowfall(vec2 p,float amp){
 vec3 c=vec3(0.);
 for(int i=0;i<6;i++){
    float k=float(i);
    vec2 a=p*mix(6.,35.,k/6.);
    a+=vec2(.96,-3.56)*t*(2.+.75*k);
    a.x+=.29*sin(2.3*t+floor(a.y)+k);
    vec4 h=texelFetch(randTex,ivec2(floor(a))&1023,0);
    vec2 q=fract(a)-.5-(h.xy-.5)*.81;
    q.x+=q.y*.27;
    q.y*=.86;
    float f=length(q)/(.009+.031*h.z);
    c+=vec3(.58,.79,1.)*pow(h.w,4.7)*amp*(.67*exp(-f*f*2.)+.057*exp(-f*.62));
 }
 return c;
}
void main(){
 t=.381*grow+.619*unfold;
 forward=normalize(aim-camera);
 right=normalize(cross(forward,vec3(0,1,0)));
 up=cross(right,forward);
 vec2 p=coord(),uv=gl_FragCoord.xy/size;
 vec3 rd=normalize(forward*lens+right*p.x-up*p.y);
 vec4 b=textureLod(town,uv,0.);
 vec3 c=b.xyz;
 if(b.w==0.)c=sky(rd);
 vec3 amber=vec3(1.,.392,.071);
 #ifdef RAIL
 vec2 lamp=project(vec3(carx-.37,3.51,0.));
 float scale=lens/length(camera-vec3(carx,3.,0));
 vec2 off=(p-lamp)/scale;
 float d=length(off);
 c+=vec3(1.,.54,.191)*(2.1*exp(-d*3.38)+.34*exp(-d*1.13)+.091*exp(-d*.33));
 c+=vec3(1.,.74,.44)*exp(-abs(off.y)*24.-d*.87)*.81;
 vec2 beam=project(vec3(carx-5.,3.12,0.))-lamp;
 vec2 local=vec2(dot(p-lamp,normalize(beam)),dot(p-lamp,normalize(vec2(-beam.y,beam.x))))/scale;
 float cloud=fb(p*6.+t);
 c+=vec3(1.,.659,.32)*.32*cloud*exp(-abs(local.y)/(.3+.23*max(0.,local.x))-.162*abs(local.x))*S(-.2,.53,local.x);
 float smoke=0.;
 for(int i=0;i<22;i++){
    float j=float(i)/21.;
    vec3 ctr=vec3(carx+1.37+22.*j,4.43+9.*pow(j,.64)+.66*sin(16.*j-3.*t)*j,.36*sin(7.*j+t));
    vec2 q=(p-project(ctr))*length(ctr-camera)/lens;
    float r=.41+5.25*pow(j,.69);
    if(length(q)>2.18*r)continue;
    float grain=fb((q+vec2(-3.1*t,3.*t))*vec2(.88,1.49)+j*1.2);
    float f=sat(1.-length(q)/r+1.39*(grain-.43))*(1.-j);
    smoke+=f*f*(.65+grain);
 }
 c=mix(c,vec3(.194,.26,.38)*(.57+fb(p*12.-t*3.)),1.-exp(-smoke*.83));
 if(b.w>0. && b.w<100. && p.y>lamp.y+.13){
    vec3 glow=textureLod(town,uv,4.).rgb;
    c+=1.38*vec3(1.,.51,.121)*max(0.,glow.r-glow.b*.82);
 }
 c+=snowfall(p,.69+1.53*(1.-unfold)+exp(-d));
 #else
 float focus=length(aim-camera)-.98;
 float blur=(1.-grow)*sat(abs(b.w-focus)*1.23);
 if(b.w>0.)c=mix(c,textureLod(town,uv,3.7*blur).rgb,.88*blur);
 vec2 lamp=project(vec3(0.,6.38,0.));
 float d=length(p-lamp);
 c+=amber*(.12*exp(-d*15.)+.6*exp(-d*51.));
  vec2 chimney=project(vec3(5.55,6.12,-3.58));
 vec2 smoke=p-chimney;
 float h=-smoke.y;
 float drift=.012*fb(p*34.-t*.74)+.05*sin(h*14.+t)*S(.0,.32,h);
 float wood=exp(-abs(smoke.x+.51*h+drift)/(.014+.24*abs(h))-3.2*abs(h))*S(.0,.03,h);
 c+=vec3(.12,.144,.159)*wood*fb(p*9.+t);
 c+=snowfall(p,1.08);
 #endif
 c+=textureLod(town,uv,5.71).rgb*.083;
 c*=1.-.47*S(.49,1.23,length(p));
 outColor=vec4(c,1.);
}