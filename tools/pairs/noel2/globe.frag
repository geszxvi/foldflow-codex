uniform sampler2D town,zbuf,firs;
const vec3 amber=vec3(1.,.395,.075);
const vec3 honey=vec3(1.,.603,.213);
const vec3 polar=vec3(.385,.672,1.);
vec3 tonemap(vec3 v){
 v=max(v*.82,vec3(0));
 return pow(sat((v*(2.51*v+.03))/(v*(2.43*v+.59)+.14)),vec3(.456));
}
float sq(float x){return x*x;}
vec3 sparkle(vec2 p,float t,float layers){
 vec3 c=vec3(0.);
 for(int j=0;j<9;j++){
    float a=float(j);
    float k=(3.9+a*a*.52)*layers;
    vec2 h=(rot(.041*sin(a))*p-vec2(.068*sin(4.1*t+a),t*(.33+.126*a)))*k;
    vec4 rnd=texelFetch(randTex,ivec2(floor(h)+j*41)&1023,0);
    vec2 d=fract(h)-.5-(rnd.xy-.5)*.8;
    float r=length(d)*62./(.72+1.23*rnd.z);
    float brightness=.015+.41*rnd.z;
    c+=mix(vec3(.74,.87,1.),honey,.4*rnd.w)*brightness*exp(-r*r);
 }
 return c;
}
float bokeh(float r){
 return .049*exp(-.51*r)+.65*(1.-S(.79,1.091,r))+.27*exp(-abs(r-.95)*12.);
}
vec3 exterior(vec2 p,float t){
 vec3 c=vec3(.001,.002,.006)+vec3(.009,.051,.097)*exp(-length(p*1.72))*fb(p*3.);
 float wave=fb(p*4.+vec2(.13*t,.06*t));
 c+=vec3(.046,.117,.127)*power(wave,3.)*S(.32,.98,length(p));
 for(int j=0;j<113;j++){
    vec4 h=texelFetch(randTex,ivec2(124,j),0);
    vec2 loc=(h.xy-.5)*vec2(2.12,2.4);
    loc.y+=.078*cos(loc.x*7.+t*.3);
    float d=length(p-loc-.056*vec2(cos(t*2.+4.*h.z),sin(2.3*t+7.*h.y)));
    float r=d/(.004+.052*power(h.z,1.6));
    vec3 tint=mix(vec3(.081,.29,.51),mix(amber,honey,h.w),step(.27,h.w));
    c+=tint*(.46+.33*sin(6.*t+h.x*33.))*bokeh(r)*(1.-.84*S(.67,1.,abs(loc.y)));
 }
 vec2 cp=p/(1.+.15*t)+vec2(.031*sin(t*4.),-.081*t);
 vec4 branch=textureLod(firs,cp/2.52+.5,1.7+1.6*S(-.86,-.35,p.y));
 c=mix(c,branch.rgb,branch.a*.95);
 c+=vec3(.94,.48,.12)*.043*exp(-length(p-vec2(.29,-.73))*6.);
 c+=.33*sparkle(p,t,.67);
 return c;
}
vec3 environment(vec3 a,float t){
 vec2 p=vec2(atan(a.x,a.z),asin(clamp(a.y,-1.,1.)));
 p.x+=.051*cos(4.*t);
 vec3 c=vec3(.005,.009,.021);
 // Long, diffused window reflections, punctuated with warm Christmas lights.
 vec2 q=rot(.29)*(p-vec2(-1.04,-.59));
 float win=(1.-S(.267,.331,abs(q.x)))*(1.-S(.41,.46,abs(q.y)));
 c+=vec3(.75,.89,1.)*win*(.1+.9*S(.009,.025,abs(q.x-.052)))*(.23+.77*S(.008,.028,abs(q.y+.027)))*3.1;
 c+=polar*2.7*exp(-sq((abs(q.x)-.397)/.029)-sq(q.y/.41));
 c+=vec3(.65,.91,1.)*.61*exp(-dot(q,q)*4.6);
 c+=vec3(.59,.83,1.)*6.*exp(-sq((p.x-1.886)/.154)-sq((p.y+.3)/.72));
 c+=honey*7.*exp(-sq((p.x+2.46)/.043)-sq((p.y-.35)/.48));
 c+=polar*3.1*exp(-sq((p.x-.58)/.57)-sq((p.y-1.105)/.022));
 vec2 cell=p*vec2(6.,9.);
 vec4 h=texelFetch(randTex,ivec2(floor(cell)+61.)&1023,0);
 vec2 d=fract(cell)-.5-(h.xy-.5)*.69;
 c+=honey*28.*exp(-dot(d,d)*126.)*power(h.z,5.);
 return c;
}
float fillet(vec2 q,vec2 size,float r){
 vec2 d=abs(q)-size;
 return length(max(d,0.))+min(0.,max(d.x,d.y))-r;
}
vec3 cap(vec2 q,vec3 c,float t){
 if(q.y>-.84)return c;
 float x=q.x,y=q.y;
 vec3 gold=vec3(1.,.515,.113);
 float curve=.006*cos(y*6.);
 float f=abs(x-curve);
 if(f<.0044 && y< -1.207)c=gold*(.18+1.43*sq(sin(690.*y+f*606.)));
 vec2 loop=q+vec2(0,1.21);
 float torus=length(loop)-.077;
 if(abs(torus)<.009)c=gold*(.21+3.46*power(.5+.5*cos(torus*310.-1.4*loop.x/.077+1.8*t),6.));
 float a=asin(clamp(x/.155,-1.,1.));
 float scallop=.019*cos(a*14.);
 if(fillet(vec2(x,y+1.036),vec2(.146,.086+scallop*.41),.004)<0.){
    float rib=sin(a*23.);
    float shine=.29+1.25*power(.5+.5*cos(9.*a+sin(7.*t)*.8+1.1*rib),4.);
    c=gold*shine*(.5+.43*rib+.107*sin(80.*a));
    float lace=abs(abs(y+1.037)-.033*(.69+.31*cos(a*12.)));
    if(lace<.006)c=gold*(.52+1.67*sin(lace*510.));
    if(abs(y+1.039)<.014 && abs(sin(a*6.))<.32)c=vec3(.093,.028,.004);
 }
 for(int j=0;j<4;j++){
    float y0=j==0?1.138:j==1?1.112:j==2?.985:.965;
    if(fillet(q+vec2(0.,y0),vec2(j==0?.113:.148,.006),.008)<0.)
      c=gold*(.13+power(.5+.5*sin((y+y0)*148.),3.)*3.)*(.46+.4*cos(a*8.+t)+.19*sq(cos(16.*a)));
 }
 return c;
}
vec3 village(vec2 v,float lod,float t){
 vec2 uv=clamp(v*.498+.5,.001,.999);
 float z=.13/(1.002-textureLod(zbuf,uv,0.).x);
 float blur=clamp((abs(1./z-1./9.)-.047)*39.,0.,3.16);
 vec4 detail=textureLod(town,uv,max(lod,blur));
 vec3 sky=mix(vec3(.002,.006,.024),vec3(.056,.124,.258),S(-1.,.01,v.y));
 sky+=stars(v+.019*t,.46);
 sky+=vec3(.047,.094,.164)*power(fb(vec2(v.x,v.y*3.)*2.),3.);
 float ridge=-.438+.33*abs(v.x)+.204*fb(vec2(5.*v.x,2.091))+.018*n(vec2(167.*v.x,9.));
 sky=mix(sky,vec3(.083,.138,.235)*(.48+fb(v*26.)),S(ridge,ridge+.016,v.y));
 vec3 c=sky*(1.-detail.a)+detail.rgb;
 vec3 small=textureLod(town,uv,lod+1.81).rgb;
 vec3 soft=textureLod(town,uv,lod+3.6).rgb;
 vec3 bloom=textureLod(town,uv,6.6).rgb;
 c+=max(vec3(0),small-.08)*.19+max(vec3(0),soft-.058)*.14+bloom*.068;
 c+=sparkle(v,t,1.);
 // Large defocused flakes drift faster than distant snow.
 for(int i=0;i<3;i++){
    float band=float(i);
    vec2 k=(v-vec2(.13*sin(3.*t+7.*band),t*(.82+.45*band)))*(3.+band*1.72);
    vec4 h=texelFetch(randTex,ivec2(floor(k)+band*73.+17.)&1023,0);
    float d=length(fract(k)-.5-(h.xy-.5)*.8)/(.016+.051*h.z);
    c+=mix(vec3(.48,.62,1.),honey,h.w)*bokeh(d)*.132*power(h.w,1.67);
 }
 // Diffracted rays from the tree topper.
 float range=15.4-3.1*grow-3.72*unfold;
 float dh=5.32-1.22*grow-2.39*unfold-3.15;
 float topY=(1.974+.085*unfold)*range*3.23/(range*range+dh*(dh-3.23));
 vec2 delta=v+vec2(0.,topY/.996);
 c+=honey*.285*exp(-length(delta)*12.)*exp(-abs(delta.x)*650.);
 c+=honey*.197*exp(-length(delta)*9.)*exp(-abs(delta.y)*510.);
 return c;
}
void main(){
 float g=grow,u=unfold,t=.428*g+.734*u;
 vec2 p=coord();
 float rad=(.271+.1*g)/(1.-.907*u);
 vec2 center=vec2(.033*(1.-g)-.018*sin(6.28*t),.061-.061*u)*(1.-u);
 vec2 q=rot(.035*(1.-u)*sin(7.*t))*(p-center)/rad;
 float r=length(q);
 vec3 c=cap(q,exterior(p,t),t);
 if(r<=1.){
    float z=sqrt(max(0.,1.-r*r));
    float edge=1.-z;
    float shell=1.-S(.4,.96,u);
    vec2 v=mix(q*(.857+.129*edge),p,S( .29,.623,u));
    float lod=clamp(.23-log2(rad),.35,2.8);
    c=village(v,mix(lod,.5,S(.3,.74,u)),t);
    vec3 normal=vec3(q,z);
    vec3 ref=reflect(vec3(0,0,-1),normal);
    float fren=.047+.94*power(edge,3.4);
    c=mix(c,environment(ref,t),fren*shell);
    float h=pow(edge,4.);
    c+=shell*h*(.13*environment(reflect(vec3(0,0,-1),normalize(vec3(q,z+.17))),t));
    c+=polar*shell*power(sat(dot(normal,normalize(vec3(-.69,-.61,.44)))),198.)*1.41;
    c+=honey*shell*power(sat(dot(normal,normalize(vec3(.69,.66,.32)))),263.)*1.75;
    float a=atan(q.y,q.x);
    c+=shell*(pow(edge,3.)*(polar*.66+amber*.75*power(cos(9.*a+3.*t),8.))+
        vec3(.71,.91,1.)*(.7+.3*sin(13.*a+9.*t))*exp(-abs(r-.986)*456.));
    c+=shell*polar*.61*exp(-abs(r-.963)*272.)*power(.5+.5*sin(7.*a),4.);
 }
 c+=vec3(.38,.66,1.)*exp(-abs(r-1.)*234.)*.47;
 finish(tonemap(c*(1.-.38*dot(p,p))));
}
