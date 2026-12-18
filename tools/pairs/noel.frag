
uniform sampler2D town;
vec3 snow(vec2 p,float t,float count){
 vec3 light=vec3(0.);
 for(int j=0;j<7;j++){
    float a=float(j);
    vec2 h=(rot(.05*sin(a))*p-vec2(.121*sin(5.*t+a),t*(.45+.13*a)))*(6.+a*a*.76)*count;
    vec4 rnd=texelFetch(randTex,ivec2(floor(h))&1023,0);
    vec2 d=fract(h)-.5-(rnd.xy-.5)*.81;
    float r=length(d)*54./(.78+1.45*rnd.z);
    light+=(.47+.32*rnd.z)*vec3(.75,.88,1.)*exp(-r*r);
 }
 return light;
}
vec3 glass(vec2 p,float t){
 vec3 c=vec3(.004,.008,.024)+vec3(.034,.12,.27)*exp(-length(p*1.72))*fb(p*4.);
 c+=vec3(.065,.19,.41)*power(fb(p*4.+.9*t),2.);
 for(int j=0;j<57;j++){
    vec4 h=texelFetch(randTex,ivec2(22,j),0);
    float d=length(p-(h.xy-.5)*2.1-.048*vec2(cos(t*5.+4.*h.z),sin(4.*t+7.*h.y)));
    float r=d/(.007+.041*h.z);
    c+=mix(vec3(.2,.52,1.),vec3(1.,.48,.093),step(.49,h.w))*(.44+.36*sin(7.*t+h.x*33.))*(.41*exp(-.51*r)+.65*(1.-S(.68,1.15,r))+.27*exp(-abs(r-.95)*12.));
 }
 return c+snow(p,t,.42)*.35;
}
void main(){
 float g=grow,u=unfold,t=.428*g+.734*u;
 vec2 p=coord();
 float rad=(.254+.114*g)/(1.-.895*u);
 vec2 center=vec2(.07*(1.-g)-.024*sin(6.28*t),.073-.076*u)*(1.-u);
 vec2 q=rot(.052*(1.-u)*sin(7.*t))*(p-center)/rad;
 float r=length(q);
 vec3 c=glass(p,t);
 vec3 gold=vec3(1.,.65,.21);
 // Fine gilded thread, eyelet and corrugated cap.
 float d=abs(length(q+vec2(0,1.216))-.064);
 if(q.y< -1.26 && abs(q.x)<.004)c=gold*.86;
 if(d<.012)c=gold*(.38+.86*exp(-d*149.));
 float cap=cos(158.*q.x);
 if(abs(q.x)<.166 && q.y> -1.159 && q.y<-.923+.015*cos(69.*q.x)){
     c=gold*(.67+.27*cap+.17*cos(12.*q.x)+.05*sin(142.*q.y));
     if(abs(q.y+1.112)<.014 || abs(q.y+1.148)<.012 || abs(q.y+.972)<.01)c*=.34+1.13*abs(sin(q.y*278.));
 }
 if(r<=1.){
    float z=sqrt(max(0.,1.-r*r));
    float edge=1.-z;
    float shell=1.-S(.4,.99,u);
    vec2 v=mix(q*(.868+.11*edge),p,S(.25,.696,u));
    vec2 uv=clamp(v*.498+.5,.001,.999);
    float lod=clamp(-log2(rad),0.,3.);
    vec4 townColor=textureLod(town,uv,lod);
    vec3 bloom=textureLod(town,uv,lod+2.6).rgb*.31+textureLod(town,uv,5.6).rgb*.26;
    vec3 sky=mix(vec3(.008,.028,.11),vec3(.174,.42,.71),S(-1.,.09,v.y));
    sky+=stars(v+.04*t,1.4);
    sky+=vec3(.17,.14,.12)*power(fb(vec2(v.x,v.y*3.)*2.),3.);
    c=sky*(1.-townColor.a)+townColor.rgb+bloom;
    c=pow(1.-exp(-c*1.5),vec3(.82));
    c+=.68*snow(v,t,.88);
    c+=vec3(1.,.51,.155)*exp(-length(v-vec2(0,-.55-.18*u))*17.)*.35;
    vec3 normal=vec3(q,z);
    vec3 ref=reflect(vec3(0,0,-1),normal);
    float a=atan(q.y,q.x);
    float facet=.5+.5*cos(floor(a*9.+edge*7.)*.72+floor(-a*9.+edge*7.)*1.41+t*5.);
    vec3 glint=vec3(.47,.74,1.)*edge*(.19+facet*.65);
    glint+=vec3(.95,.97,1.)*power(sat(dot(normal,normalize(vec3(-.57,-.61,.64)))),49.);
    glint+=vec3(.45,.72,1.)*power(sat(dot(normal,normalize(vec3(-.47,-.58,.65)))),11.)*.49;
    glint+=gold*power(sat(dot(ref,normalize(vec3(.87,.41,-.38)))),32.);
    glint+=vec3(.7,.82,1.)*(.7+.3*sin(13.*a+9.*t))*exp(-abs(r-.98)*220.);
    glint+=vec3(.73,.88,1.)*power(sat(dot(ref,normalize(vec3(-.68,.74,-.23)))),12.);
    c+=glint*shell;
 }
 c+=vec3(.5,.71,1.)*exp(-abs(r-1.)*105.)*.46;
 finish(c*(1.-.24*dot(p,p)));
}
