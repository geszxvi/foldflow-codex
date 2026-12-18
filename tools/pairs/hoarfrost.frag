
uniform sampler2D ice;
vec3 lanterns(vec2 p,float t){
 vec3 c=vec3(.012,.036,.086)+vec3(.03,.16,.28)*power(fb(p*2.7),2.);
 for(int i=0;i<42;i++){
   vec4 h=texelFetch(randTex,ivec2(130,i),0);
   vec2 center=vec2(1.96*h.x-.98,-.38+.96*h.y+.16*sin(h.x*9.));
   float r=length(p-center)/(.014+.057*h.z);
   vec3 tint=h.w<.4?vec3(.17,.56,.99):vec3(1.,.51,.157);
   float lum=.43+.19*cos(8.*t+36.*h.x);
   c+=tint*(.61+.36*h.y)*lum*(.51*exp(-.51*r)+.65*(1.-S(.68,1.19,r))+.27*exp(-abs(r-.95)*12.));
 }
 return c;
}
void main(){
 float t=.09+.301*grow+.599*unfold;
 vec2 p=coord()*(1.-.029*t);
 p=rot(.034*t-.021)*p;
 vec2 st=p/2.13+.5;
 vec4 b=textureLod(ice,st,0.);
 b=(b*2.+textureLod(ice,st+.000126,0.)+textureLod(ice,st-.000126,0.))*.25;
 float dust=fb(p*58.);
 float seed=n(p*379.);
 float depth=b.y+(seed-.5)*.021;
 float mask=S(.005,.145,b.w)*S(-.014,.018,t-depth);
 float light=sin(5.*p.x+3.*p.y-7.*t+.2*dust);
 vec3 ray=vec3(.21,.57,.97);
 vec3 c=lanterns(p*(1.+.13*t)+.06*t,t);
 float spread=fb(p*4.+.39*dust);
 float amount=S(.27,.8,spread+.13*t-.18+dot(p,p)*.25);
 c+=vec3(.13,.41,.69)*amount*power(dust,2.)*(.52+.58*seed);
 c+=vec3(.11,.29,.45)*(.23+.6*spread)*(.55+.35*light);
 float face=sat(.33+.56*b.z*light+.19*b.w+.21*seed);
 vec3 crystal=mix(vec3(.045,.147,.275),vec3(.71,.91,1.),face);
 crystal+=vec3(.41,.6,.81)*power(1.-b.x,5.);
 crystal+=vec3(.41,.62,.76)*power(b.x,9.);
 crystal*=.54+.45*b.w+.36*seed;
 crystal+=vec3(.69,.87,1.)*power(sat(b.z*light),11.);
 crystal+=ray*.84*exp(-abs(depth-t+.019)*32.);
 c=mix(c,crystal+.24*c,mask);
 for(int i=0;i<4;i++){
    vec2 g=p*(8.+float(i)*12.);
    vec4 h=texelFetch(randTex,ivec2(floor(g))&1023,0);
    vec2 d=(fract(g)-.5-(h.xy-.5)*.7);
    float v=max(0.,sin(7.*t+18.*h.z));
    float l=exp(-length(d)*71.)+.48*exp(-min(abs(d.x),abs(d.y))*310.-length(d)*14.);
    c+=vec3(.76,.91,1.)*l*power(v,5.)*power(h.w,3.)*2.;
 }
 float flare=power(sat(1.-abs(p.x-.33*p.y+.91-t*1.48)),14.);
 c+=vec3(.48,.71,.86)*flare*(.09+mask*(.3+.32*seed));
 c*=1.-.26*length(p);
 finish(c);
}
