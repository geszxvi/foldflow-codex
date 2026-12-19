
float fb2(vec2 v){
 float j=0.,b=.53;
 for(int k=0;k<8;k++){vec2 f=fract(v);j+=b*n(floor(v)+f*f*(3.-2.*f));v=rot(1.34)*v*2.15+41.;b*=.5;}
 return j;
}
vec3 fire(float x){
 vec3 warm=vec3(1.,.103,.015),hot=vec3(1.,.47,.075);
 return x*mix(warm,hot,S(.03,1.3,x))+x*vec3(.11,.1,.19)*S(1.8,5.,x);
}
vec3 eruption(vec2 p,float angle,float scale,float t,float seed){
 vec2 a=rot(-angle)*p;vec2 q=vec2(a.y,length(a)-1.)/scale;
 if(abs(q.x)>2.||q.y>2.5||a.x<0.)return vec3(0);
 q.x+=q.y*(.38*sin(seed)+.12*sin(t+seed));
 vec2 v=q*vec2(1.,.72)+vec2(10.+seed,-t*.47);
 float sim=fb2(v*2.1)-.5;
 q+=.53*vec2(sim,fb2(v*3.+4.)-.5);
 q.y+=.18+.16*sin(q.x*4.+seed+t);
 float r=length(q),u=atan(q.y,q.x);
 float s=fb(vec2(r*29.,u*2.-t*1.6)+seed);
 float w=fb2(vec2(78.*r+2.*s,3.*u+t*3.)+seed);
 float f=power(1.-abs(2.*w-1.),6.)*.094+power(s,6.)*4.5+power(w,7.)*3.;
 f*=exp(-abs(r-.76)*4.)+.4*exp(-abs(r-.39)*9.);
 f*=power(fb2(v*4.),3.)*9.;
 return fire(f*1.9)*vec3(1.,.46,.27);
}
uniform vec2 shutter=vec2(0.);
vec3 frame(float g,float u){
 float t=g+u*1.78,m=size.x<1400.?u:0.;
 vec2 p=coord();float R=.30+1.14*pow(1.-g,2.)+.188*u-.182*m;
 vec2 center=vec2(-.61,.91)*pow(1.-g,2.);
 vec2 q=(p-center)/R;
 vec2 off=rot(.52-g*.77-1.11*u)*vec2(.51*(1.-g)+.175*(1.-u)+.016,0.);
 float r=length(q),d=r-1.,a=atan(q.y,q.x);
 vec2 dir=q/max(r,.0001);
 vec2 H=rot(.023*t)*dir;
 float moon=length(q-off)-1.009+.0007*fb(H*592.)+.0009*n(H*1447.);
 float rad=length(p);
 vec2 sky=rot(.47)*(p*(.7+g*.3-u*.16))+vec2(.22,-.1*t);
 float clouds=fb2(sky*2.+fb2(sky*3.));
 vec3 c=vec3(.022,.055,.11)*power(clouds,3.)+vec3(.0005,.001,.004);
 c+=stars(sky*1.4,.51)*(.3+clouds);
 c+=stars(sky*2.6+.01*t,.18)*clouds;
 float turbul=fb2(H*5.+fb(H*15.-d*2.));
 vec2 jet=rot(.083*max(d,0.)*sin(3.*a+t*.54))*H*(1.+.032*d)+.051*turbul+.035*fb(H*18.+d*3.);
 float shaft=fb2(jet*45.+fb(jet*12.));
 float spike=power(shaft,5.)*12.+.09;
 float small=n(jet*514.);
 float stream=power(fb(jet*173.),4.)+power(small,3.)*.52;
 float fall=max(d,0.);
 float h=power(turbul,3.)*5.+.14;
 float smoke=fb2(q*3.2+fb2(q*5.-.72*t)+.6*fb2(q*11.4));
 c+=fire(power(smoke,6.)*4.8*exp(-fall*2.3)*h)*vec3(1.,.53,.39);
 c+=vec3(.78,.32,.115)*exp(-fall*2.8/h)*spike*(.026+stream*.19)*(.6+u);
 c+=vec3(.9,.26,.04)*exp(-fall*10.)*spike*.62*(.35+stream);
 c+=fire(h*power(shaft,2.)*4.*exp(-fall*17.));
 float hot=0.;
 if(d<.6&&moon>-.003){
   vec3 loop=vec3(0.);
   loop+=eruption(q,-.65,.21+.22*u,t,8.);
   loop+=eruption(q,2.86,.16+.15*sin(t),t,73.);
   loop+=eruption(q,-2.62,.11+.06*t,t,41.);
   loop+=eruption(q,1.04,.12+.03*u,t,15.);
   loop+=eruption(q,.4,.075,t,55.);
   c+=loop*S(.6,.44,d);
   vec2 surface=q/(1.+.25*sqrt(max(.0,1.-r*r)))+vec2(.029,-.021)*t;
   vec2 v=surface*14.;
   float swirl=fb2(v+.46*fb(v+t*.42));
   float fir=fb2(v*3.+swirl*4.3+fb(v*4.)-t*.88);
   float grain=fb2(v*16.+4.*fir+t*.74);
   hot=power(fir,3.)*5.+power(grain,4.)*2.+power(swirl,6.)*21.;
   float ridge=fb2(H*98.+d*21.+5.*turbul-t*2.);
   float ds=d-.018*(ridge-.48);
   float fil=power(ridge,4.)*12.+power(grain,4.)*5.;
   c+=fire(fil*2.7*exp(-abs(ds)*49.));
   c=mix(c,fire(.15+hot*1.67)*vec3(1.,.83,.64),S(.002,-.002,ds));
   c+=fire((1.75+hot)*exp(-abs(ds)*148.));
 }
 vec2 l=normalize(-off);
 vec2 z=rot(.17*t)*(q-off);
 float b=fb2(z*8.+fb2(z*18.));
 vec3 rock=vec3(.001,.0012,.0027)+vec3(.015,.021,.033)*power(b,3.)*(r+.05);
 rock+=vec3(.073,.026,.008)*exp(12.*min(moon,0.))*power(sat(dot(dir,l)),2.);
 c=mix(rock,c,S(-.0014,.0014,moon));
 vec2 light=q-l*1.001;
 float lum=length(light);
 float flare= (.018+.48*power(u,3.)+.59*exp(-pow((u-.83)*9.,2.)))*(.86+.14*sin(23.*t));
 vec2 streak=rot(-.17)*light;
 float glint=.077/(.004+lum*lum*5.)+.06*exp(-lum*1.21)+3.*exp(-lum*12.);
 glint+=exp(-abs(streak.y)*145.-abs(streak.x)*2.1)*.86;
 glint+=exp(-abs(streak.x)*165.-abs(streak.y)*4.)*.52;
 glint+=exp(-lum*4.)*power(abs(sin(atan(light.y,light.x)*6.)),27.)*1.5;
 c+=vec3(1.,.52,.17)*glint*flare;
 c+=vec3(1.,.32,.08)*exp(-abs(moon)*90.)*S(.031,-.003,d)*(.32+u*2.);
 c+=vec3(.26,.052,.009)*exp(-abs(moon)*21.)*S(.11,-.006,d);
 c*=1.-.75*S(.69,1.48,rad);
 return clamp(c,0.,20.);
}
void main(){
 vec3 total=vec3(0);
 for(int j=-1;j<=1;j++){
 vec2 v=clamp(vec2(grow,unfold)+float(j)*shutter,0.,1.);
 total+=frame(v.x,v.y);
 }
 outColor=vec4(total/3.,1.);
}
