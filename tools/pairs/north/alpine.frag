
vec3 flare(vec2 p,float bright,float s){
 vec2 a=p*vec2(1.,.945);
 float r=length(a);
 vec3 light=vec3(1.,.655,.266),sun=vec3(1.,.81,.48);
 float k=atan(p.y,p.x);
 vec3 col=light*(.32*exp(-r*1.14)+.46*exp(-r*3.4));
 col+=sun*(.47*exp(-r*1.32)*power(abs(sin(k*6.+.9)),67.)+.87*exp(-r*5.7));
 vec2 v=rot(-.068)*a;
 col+=sun*.27*exp(-abs(v.y)*58.-abs(v.x)*.51);
 col+=light*.22*exp(-abs(v.x)*76.-abs(v.y)*1.12);
 return col*bright*(.65+.35*s);
}
void main(){
 float g=grow,u=unfold,t=1.6*g+3.*u;
 vec2 wh=vec2(textureSize(vista,0)),s=src;
 vec2 p=coord();
 float br=S(.15,.43,g);
 float sweep=bell((g-.40)*8.);
 vec2 lens=vec2(662.,767.);
 vec2 q=s-lens;
 float r=length(q*vec2(1.,.937));
 float zip=S(0.,1.,u);
 float depth=0.;
 if(s.y<0.){s.y=-s.y; depth+=s.y*.019;}
 if(s.y>1252.){s.y=2504.-s.y;depth+=(1252.-s.y)*.019;}
 vec2 st=s/wh;
 float distant=(1.-S(398.,525.,s.y))+S(923.,994.,s.x)*(1.-S(654.,820.,s.y));
 float focus=2.3*sat(distant)*(1.-S(.47,.98,u));
 float blur=S(43.,75.,r)*(1.-S(.06,.57,u));
 vec3 c=getpic(vista,st,lod+focus+depth+blur*2.75);
 if(blur>.01){
    vec3 sum=vec3(0.);
    for(int i=0;i<11;i++){
      float k=float(i);
      vec2 dir=vec2(cos(k*2.4),sin(k*2.4));
      vec3 z=getpic(vista,st+dir*blur*sqrt(k+.18)*.00098,lod+focus+depth+blur*3.4);
      sum+=z*z;
    }
    c=mix(c,sqrt(sum/11.),blur);
 }
 float glimmer=S(.57,.98,c.r)*S(.06,.32,c.r-c.b);
 float lights=2.3*sin(.028*s.x+t*4.)+.24*cos(s.y*.3-t);
 vec2 a=(s-vec2(660.,768.))*vec2(8.86,8.74)+vec2(611.,604.);
 vec2 m=a/vec2(textureSize(macroTex,0));
 float d=min(min(m.x,1.-m.x),min(m.y,1.-m.y));
 if(d>0.){
   vec3 micro=getpic(macroTex,m,lod+3.13);
   float amt=S(.001,.144,d)*(1.-S(.45,.84,u));
   float keep=(1.-S(42.,70.,r))*S(.018,.138,d);
   float cutoff=S(37.,53.,r);
   micro=getpic(macroTex,m,lod+3.13+cutoff*3.8);
   c=mix(c,micro,amt*keep);
 }
 float bulb=(1.-S(28.,38.,r));
 float nearS=bell((s.x-657.)/124.)*bell((s.y-774.)/64.);
 float left=length(s-vec2(319.,763.));
 float lampMask=max(bulb,1.-S(29.,39.,left));
 vec3 cool=c*vec3(.79,.88,1.)*.37;
 cool=mix(cool,vec3(dot(c,vec3(.33)))*vec3(.36,.45,.56),lampMask);
 c=mix(cool,c,.28+.72*br);
 c*=1.-.24*(1.-br)*lampMask;
 float bl=clamp(br*.62+sweep*.82+.52*bell((u-.61)*6.)+.29*u,0.,1.4);
 c+=flare(q/(17.+39.*u),bl,br);
 c+=flare((s-vec2(319.,763.))/(16.+32.*u),bl*.83,br);
 vec3 lamp=vec3(1.,.594,.192);
 c+=lamp*glimmer*(.23+.14*lights)*br;
 float bloom=textureLod(vista,st,3.).r;
 c+=vec3(.36,.163,.047)*S(.36,.82,bloom)*S(738.,573.,s.y)*(.74+.32*lights);
 float flash=bell((t-3.68)*2.1);
 c+=vec3(.56,.23,.087)*flash*bell((q.y+.07*q.x)*.084)*bell(q.x/404.);
 c+=lamp*glimmer*.34*bell((s.x-250.-t*180.)/72.);
 float shimmer=bell((s.x+.57*(s.y-721.)-764.+(t-1.6)*114.)/15.);
 float spec=pow(max(0.,c.r*.67+c.g*.37),3.);
 c+=vec3(.86,.64,.33)*(.49*shimmer+.22*bell((s.x-554.-112.*u)/41.))*spec*S(685.,735.,s.y)*S(882.,783.,s.y);
 float glass=bell((q.x-36.*cos(1.09+t*1.7)+q.y*.22)/3.);
 c+=vec3(.46,.694,1.)*glass*S(46.,30.,r)*.14;
 float ground=S(951.,1040.,s.y);
 float beam=gauss((s-vec2(573.-(s.y-1040.)*.47,1064.))/vec2(162.,113.))+gauss((s-vec2(126.,986.))/vec2(137.,60.));
 c+=lamp*(.13+.2*bl)*beam*ground;
 for(int k=0;k<2;k++){
    vec2 l= k==1?vec2(319.,763.):lens;
    vec2 rel=s-l;
    float ang=rel.x+.53*rel.y;
    float dust=fb(s*.024+vec2(t*.66,-t*.77));
    float cone=bell(ang/(15.+abs(rel.y)*.28))*S(-18.,29.,rel.y)*S(384.,61.,rel.y);
    c+=lamp*cone*dust*.20*br;
 }
 float windows=gauss((s-vec2(1039.,537.))/vec2(150.,135.));
 c+=vec3(.95,.359,.088)*windows*.074*(1.+.27*sin(t*4.02));
 vec2 chimney=(s-vec2(1102.,279.))/vec2(38.,123.);
 vec2 trail=(s-vec2(956.,882.))/vec2(176.,43.);
 float vapor=fb(trail*vec2(5.,2.8)-vec2(t*1.48,-t*.6)+fb(trail*4.+t));
 float exhaust=S(-.05,.17,trail.x)*gauss((trail-vec2(.52,-.58))*vec2(1.61,1.1))*vapor;
 float smoke=fb(chimney*vec2(1.,3.)+t);
 c=mix(c,vec3(.63,.795,1.),exhaust*.50+smoke*gauss(chimney+vec2(0.,.72))*.22*S(.02,-.26,chimney.y));
 float fog=fb(p*2.-t*.72);
 c+=vec3(1.,.481,.19)*sweep*.14*fog;
 c*=1.-.58*S(.0,208.,abs(src.y-s.y));
 finish(grade(c));
}