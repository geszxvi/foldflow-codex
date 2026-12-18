
uniform sampler2D ice;
float t;
vec3 azure=vec3(.26,.64,1.);
vec3 sun=vec3(1.,.51,.207);
float H(vec2 v){v=abs(v);return max(v.y,.8660254*v.x+.5*v.y);}
vec2 fold(vec2 q){
 float a=atan(q.y,q.x);
 return rot(-floor(a*3./pi+.5)*pi/3.)*q;
}
// Truncated basal prisms with bevel, hollow ribs, lateral growth terraces.
float blade(vec2 v,float L,float w){
 float x=v.x, y=abs(v.y);
 float width=w*(1.-.145*clamp(x/max(.0001,L),0.,1.));
 float b=min(width-y,min(.866*(x+w)-.5*y,.866*(L-x)-.5*y));
 return min(b,min(.73*w-.29*y,.53*w+.37*y));
}
float plate(vec2 q,float r){
 float d=H(q);
 float e=r-d;
 return min(e,r*(.134+.058*abs(sin(19.*d/max(.01,r))))+.18*abs(q.y));
}
float height(vec2 p,float g){
 vec2 v=fold(p); v.y=abs(v.y);
 float m=min(.042,g*.102+.011);
 float h=blade(v,g,m);
 h-=.007*exp(-abs(v.y-.021)*450.);
 h=max(h,plate(v,min(.158,g*.69))+.004);
 float core=H(v);
 if(core<.156)h=.03+.002*cos(170.*core)+.005*cos(310.*core)+.062*v.y-.012*S(.106,.134,core)+.008*exp(-abs(core-.084)*215.);
 for(int j=2;j<4;j++){
    float a=.12+.051*float(j);
    vec2 l=rot(pi/3.)*(v-vec2(a,0.));
    h=max(h,blade(l,min((g-a)*.81,.44*a),.009*S(.0,.08,g-a)));
 }
 float stem=.009-abs(v.y-.009);
 h+=max(stem,0.)*.44;
 for(int i=0;i<13;i++){
    float s=float(i);
    float a=.142+s*.061;
    float len=mix(.1,.36,S(.14,.485,a))*(1.-S(.42,1.05,a));
    float size=.23+.84*pow(.5+.5*cos(s*2.04-.30),1.25);
    len*=size*1.04;
    float L=min(len,(g-a)*.85);
    if(L<-.044)continue;
    float w=(.009+.017*size)*S(-.02,.08,L);
    vec2 l=rot(-pi/3.)*(v-vec2(a,0));
    h=max(h,blade(l,L,w));
    if(size>.645){
       h=max(h,plate(l-vec2(L-.022,0.),min(L,.046)*.9));
       for(int j=1;j<=6;j++){
          float J=.047*float(j);
          float dl=min((L-J)*.7,.141*(1.-J/.4)*(.78+.26*sin(float(j)*1.6)));
          if(dl<-.02)continue;
          vec2 b=l-vec2(J,0);
          h=max(h,blade(rot(pi/3.)*vec2(b.x,abs(b.y)*-1.),dl,.0108));
          if(dl>.018){
            vec2 twig=rot(pi/3.)*vec2(b.x,-abs(b.y));
            for(int k=1;k<=3;k++){
               float fork=.025*float(k);
               vec2 end=twig-vec2(fork,0);
               end.y=-abs(end.y);
               h=max(h,blade(rot(pi/3.)*end,min((dl-fork)*.69,.035),.0039));
            }
          }
       }
    }
 }
 h=max(h,plate(v-vec2(min(.919,g-.058),0.),.053*S(.39,.87,g)));
 h=max(h,plate(v-vec2(.362,0.),.056*S(.324,.52,g)));
 h=max(h,plate(v-vec2(.65,0.),.051*S(.63,.86,g)));
 h+=.004*exp(-abs(v.y)*189.)*S(.003,.011,h);
 return h;
}
vec3 environment(vec2 p){
 vec2 q=rot(.11*t)*p+vec2(.09*t,.025*t);
 float sky=fb(q*2.7+.23*t);
 vec3 c=vec3(.002,.006,.02)+vec3(.014,.104,.21)*pow(sky,3.);
 c+=vec3(.028,.13,.245)*exp(-length(q-vec2(.52,-.65))*3.6);
 c+=vec3(.149,.054,.013)*exp(-length(q+vec2(.44,-.36))*4.);
 for(int i=0;i<4;i++){
    float s=2.7+float(i)*2.12;
    vec2 grid=(q+.02*float(i)*t)*s;
    vec4 r=texelFetch(randTex,ivec2(floor(grid)+510.)&1023,0);
    float d=length(fract(grid)-.5-(r.xy-.5)*.51);
    float z=d/(.055+.123*r.z);
    vec3 col=mix(sun,azure,S(-.36,.41,q.x-q.y+r.x-.54));
    float bokeh=.24*exp(-z*z*.49)+.44*(1.-S(.74,1.1,z))+.36*exp(-abs(z-.93)*9.);
    c+=col*bokeh*pow(r.w,5.)*(.25+.21*sin(6.*t+54.*r.y));
 }
 return c;
}
vec3 rime(vec3 c,vec2 p,float lod,float strength){
 vec4 cell=textureLod(ice,p*.472+.5,lod);
 float d=fb(p*81.);
 float mask=S(.005,.36,cell.w)*(1.-S(.04+.69*t,.186+.72*t,cell.y));
 float streak=cos(6.*p.x+4.*p.y-6.*t);
 float light=cell.z*streak*.56+.29+.41*d;
 vec3 val=azure*(.044+.52*light*light)*(.21+cell.w);
 val+=vec3(.95,.97,1.)*pow(sat(light),8.)*.61;
 return mix(c,val+c*.6,mask*strength);
}
vec3 glints(vec2 q){
 vec3 l=vec3(0);
 for(int i=0;i<3;i++){
    vec2 v=rot(.43)*q*(9.+17.*float(i));
    vec4 r=texelFetch(randTex,ivec2(floor(v))&1023,0);
    vec2 d=(fract(v)-.5-(r.xy-.5)*.64);
    float s=pow(sat(sin(17.*t+46.*r.z)),8.)*pow(r.w,5.);
    float ray=exp(-length(d)*51.)+.34*exp(-min(abs(d.x),abs(d.y))*117.-length(d)*12.);
    l+=vec3(.79,.91,1.)*ray*s*4.8;
 }
 return l;
}
void main(){
 t=.31*grow+.69*unfold;
 vec2 p=coord();
 vec3 c=environment(p);
 c=rime(c,rot(-.39+.054*t)*p*.72+.18,3.,.58);
 c=rime(c,p*(.95+.034*t),1.86,.51);
 c+=glints(p)*.76;
 vec2 q=rot(.47-.67*t)*(p-vec2(.02-.02*t,.118-.076*t));
 q/=vec2(.751,.754)*(.87+.13*t)*(1.-(size.x<1400.?.43*unfold:0.));
 q.x/=mix(.72,.955,t);
 q/=1.-q.x*.14*(1.-t);
 float g=.294+.269*grow+.437*unfold;
 vec2 vq=q+vec2(fb(q*41.),fb(q*51.7+5.))*.0038;
 float z=height(vq,g);
 float behind=height(vq+vec2(.004,.012-.009*t),g-.002);
 vec3 frostedge=azure*(.022+.16*abs(sin(53.*q.y+34.*q.x)));
 c=mix(c,frostedge,S(-.001,.002,behind)*.88);
 float flakes=fb(q*107.);
 float grain=n(q*522.);
 float rough=fb(q*321.);
 z+=(flakes-.49)*.0021+(grain-.5)*.00024;
 float dx=dFdx(z),dy=dFdy(z);
 float rim=S(-.0014,.0014,z);
 float den=clamp(z/.034,0.,1.);
 vec3 normal=normalize(vec3(dx,dy,.00137));
 vec3 refr=refract(vec3(0,0,-1),normal,.763);
 vec3 ref=reflect(vec3(0,0,-1),normal);
 vec3 beam=normalize(vec3(-.84+1.29*t,.53-.94*t,.59));
 float lum=pow(sat(dot(normal,beam)),5.);
 float fac=pow(1.-normal.z,3.);
 vec2 r=ref.xy;
 vec3 scatter=mix(azure,vec3(.91,.952,1.),den*.32);
 float spark=power(sat(dot(ref,beam)),76.);
 float strip=exp(-abs(dot(r,vec2(.75,.49))-.15*sin(t*7.+q.x*3.)+.15*q.y)*32.);
 float ledge=exp(-abs(z-.005)*390.)+.72*exp(-abs(z-.014)*637.);
 float air=S(.61,.76,rough)*(.66+grain);
 float cracks=pow(.5+.5*cos(z*2410.+flakes*2.),5.)*.18;
 vec3 icec=environment(p+refr.xy*.81)*.43;
 vec3 refl=vec3(.83,.96,1.)*pow(sat(dot(normal,normalize(vec3(.69,-.32,.81)))),54.);
 float mirror=pow(sat(dot(normal,normalize(vec3(-.69,.55,.65)))),24.);
 icec+=refl*2.3+vec3(.32,.68,1.)*mirror*1.8;
 float trace=exp(-abs(z-.002)*730.)+.65*exp(-abs(z-.008)*840.);
 icec+=mix(vec3(.12,.32,.61),vec3(.7,.93,1.),rough)*trace*(.52+1.93*lum);
 icec+=scatter*(.005+.009*den+.063*ledge+.13*lum+.05*cracks+.27*air);
 icec+=scatter*(fac*.42+.31*strip+spark*3.8)*(.44+.74*rough);
 icec+=vec3(.75,.9,1.)*exp(-abs(z)*1000.)*.35;
 icec+=sun*exp(-length(r-vec2(-.49,.18))*14.)*1.27;
 float reflection=dot(q,normalize(vec2(.8,.41)));
 icec*=.67+.35*sin(reflection*3.1-3.1*t+.62)+.48*pow(.5+.5*cos(q.x*4.+.91),4.);
 float caustic=exp(-abs(sin(4.*q.x+q.y*2.-7.4*t+rough*.36))*12.);
 icec+=vec3(.69,.85,1.)*caustic*(.15+2.55*ledge+1.35*mirror);
 icec+=glints(q*.75);
 icec+=sun*.27*exp(-length(q+vec2(.46,-.26))*4.)*(.06+2.3*lum+.76*ledge);
 c=mix(c,icec,rim);
 for(int i=0;i<3;i++){
    vec2 grid=(p-vec2(.075,.21)*t*float(i+1))*(5.+7.*float(i));
    vec4 r=texelFetch(randTex,ivec2(floor(grid)+417.)&1023,0);
    float d=length(fract(grid)-.5-(r.xy-.5)*.8);
    c+=vec3(.69,.85,.98)*pow(r.z,7.)*(.059+.05*sin(6.*t+11.*r.x))*exp(-d*d*(165.+1002.*r.w));
 }
 c*=1.-.36*S(.55,1.24,length(p));
 outColor=vec4(c,1.);
}