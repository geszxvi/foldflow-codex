
uniform sampler2D jove,stone,eu,rust,earth,cloud,ring;
float t,portrait;
vec3 c,key;
vec2 p;
vec3 night(vec2 q){
 vec2 a=rot(-.72)*q;
 float b=fb(a*2.7+11.);
 float stuff=fb(a*8.+1.45*b);
 float d=fb(a*24.+2.*stuff);
 float band=exp(-abs(a.y+.29+b*.46+.14*stuff)*3.5);
 float clouds=pow(1.34*stuff,3.8)*band*(1.-S(.39,.73,d)*.78);
 vec3 dust=mix(vec3(.028,.073,.193),vec3(.31,.123,.052),S(.43,.64,b));
 vec3 stars1=stars(q,2.1);
 return vec3(.0007,.0013,.003)+dust*clouds+stars1*stars1*(.31+2.*band);
}
vec3 jupiter(vec2 uv){
 vec2 a=(uv-vec2(.201,.625))*vec2(2.,1.4);
 float d=length(a);
 vec2 pl=uv*vec2(282.,153.);
 vec2 w=vec2(fb(pl),fb(pl+39.))-.5;
 float m=fb(pl*2.4+3.1*w);
 vec2 whirl=rot(-.85*t*exp(-d*d*341.))*a;
 uv+=(whirl-a)/vec2(2.,1.4);
 uv.x+=.0043*sin(uv.y*123.)*(t-.38)*S(.049,.103,d);
 uv+=w*.002+.00067*vec2(m,-m);
 uv.y=clamp(uv.y,.076,.925);
 vec3 col=texture(jove,uv,-.39).rgb;
 col*=1.08;
 float ridge=fb(uv*vec2(1572.,1145.)+w*5.+3.*m);
 float z=.49*(ridge-.48)+.19*(m-.55);
 col*=1.+z+.116*(n(uv*5700.)-.5);
 col=pow(col,vec3(2.56,2.72,2.81));
 return col*vec3(.98,.85,.77);
}
vec2 uvmap(vec3 v){return vec2(atan(v.x,v.z)/(2.*pi),asin(clamp(v.y,-1.,1.))/pi)+.5;}
vec3 sunAt(vec2 off,float r){
 float d=length(off)/r;
 vec3 k=vec3(1.,.51,.19);
 return vec3(10.,7.,4.)*(1.-S(.84,1.,d))+k*(4.*exp(-d*1.42)+.72*exp(-d*.33)+.052*exp(-d*.07))+
   k*(.6*exp(-abs(off.y+.09*off.x)*220.-d*.15)+.09*exp(-abs(off.x-.03*off.y)*215.-d*.25));
}
void body(int id,vec2 center,float r,float a){
 vec2 xy=rot(a)*(p-center)/r;
 float ds=length(xy),edge=1./(1252.*r);
 if(ds>1.3)return;
 vec3 N=vec3(xy,sqrt(max(0.,1.-ds*ds)));
 vec3 L=normalize(vec3(rot(a)*key.xy,key.z));
 float l=dot(N,L);
 float mu=N.z;
 vec3 base=vec3(0.),atm=vec3(.33,.51,1.);
 vec3 extra=vec3(0);
 vec2 uv=uvmap(N);
 if(id==5){
    uv+=vec2(-.255+.033*t,-.012+.033*t);
    base=jupiter(uv);
    atm=vec3(.87,.64,.41);
    #ifndef PARADE
    float shadow=length(xy-vec2(-.714+.56*t,.02+.12*t));
    base*=.034+.966*S(.039,.052,shadow);
    for(int i=0;i<6;i++){
      float f=float(i);
      vec2 storm=vec2(.203+.021*sin(f*8.),.591+.068*cos(f*2.03));
      float flash=power(sat(cos(51.*t+7.*f)),25.)*(S(.01,.08,t)*(1.-S(.19,.366,t)));
      float d=length((uv-storm)*vec2(106.,53.));
      extra+=flash*vec3(.26,.65,1.49)*exp(-d*4.2)*(1.+2.*fb(uv*2981.));
    }
    #endif
 }else if(id==4){
    vec3 u=N;u.yz=rot(-.742+.184*t)*u.yz;u.xz=rot(.46*t-.21)*u.xz;
    vec2 k=u.xy*.49+.5;
    vec3 dirt=texture(rust,k,-.64).rgb;
    float f=fb(k*469.+2.*fb(k*74.));
    base=pow(dirt,vec3(1.9,2.34,2.51))*vec3(1.25,1.04,1.05)*(.58+f*.79);
    atm=vec3(1.,.34,.116);
 }else if(id==3){
    uv.x+=.06+.05*t;
    vec3 soil=texture(earth,uv).rgb;
    float clouds=texture(cloud,uv+.006*t).x;
    base=mix(soil*.87+vec3(.003,.051,.17),vec3(.93,.961,.99),clouds);
    base=base*base;
    extra+=vec3(.15,.23,.49)*pow(1.-mu,1.7)*sat(l+.13);
    atm=vec3(.082,.42,1.);
 }else if(id==6){
    float y=uv.y+.0027*fb(xy*22.);
    float f=.57+.18*sin(y*31.)+.17*n(vec2(y*65.,5.))+.16*n(vec2(y*291.,4.));
    base=mix(vec3(.297,.182,.098),vec3(.97,.798,.533),f);
    base=mix(base,vec3(.117,.19,.28),S(.16,.42,abs(y-.5)));
    atm=vec3(.72,.84,1.);
    float proj=length(N.xz-N.y*L.xz/L.y);
    if(N.y*L.y<0.)base*=1.-.86*texture(ring,vec2(clamp(.31+.811*(proj-1.526),0.,1.),.5)).g;
 }else if(id==9){
    vec3 u=N;u.xz=rot(.77*t-.63)*u.xz;
    vec2 k=vec2(.5,.374)+u.xy*vec2(.315,.286);
    vec3 ice=texture(eu,k,-.6).rgb;
    base=pow(ice,vec3(2.))*vec3(.99,1.17,1.43)*(.65+.9*fb(k*237.));
    atm=vec3(.05,.074,.11);
 }else if(id==1){
    base=vec3(.61,.55,.49)*pow(texture(stone,uv).r,1.55);
    atm*=.12;
 }else if(id==2){
    base=vec3(.99,.52,.174)*(.48+.79*fb(xy*6.));
    atm=vec3(1.,.6,.18);
 }else{
    float f=.75+.14*fb(xy*8.)+.16*cos(xy.y*19.+.38*fb(xy*11.))+.096*n(vec2(xy.y*98.,1.));
    base=(id==7?vec3(.22,.74,.85):vec3(.032,.163,.62))*f;
 }
 float edgeLight=exp(-abs(ds-1.)*99.)+.17*exp(-abs(ds-1.)*14.);
 vec3 color=base*(vec3(.006,.011,.024)+pow(sat(l),.76)*(.53+.59*mu)*vec3(1.13,1.,.932));
 color+=atm*pow(1.-mu,3.55)*(.013+.38*sat(l+.11)) + extra;
 c=mix(c,color,1.-S(1.-edge*.63,1.+edge*.63,ds));
 c+=atm*edgeLight*sat(l+.02)*.334;
}
void saturn(vec2 center,float r){
 vec2 v=rot(.49)*(p-center)/r;
 float rad=length(v/vec2(1.,.335));
 float w=fwidth(rad);
 vec3 ice=textureLod(ring,vec2(clamp(.31+.811*(rad-1.526),0.,1.),.5),max(0.,log2(max(.2,w*7240.)))).rgb;
 vec3 old=c;
 body(6,center,r,.49);
 if(rad>1.19&&rad<2.36&&(length(v)>1.||v.y>0.)){
    vec3 l=vec3(rot(.49)*key.xy,key.z);
    vec3 pos=vec3(v,v.y*2.82);
    float shadow=dot(pos,l)>0.?1.:S(.95,1.03,length(cross(normalize(l),pos)));
    c=mix(c,ice*ice*(.026+.91*shadow),S(.01,.63,ice.g));
 }
}
void main(){
 float g=grow,u=unfold;
 t=.37*g+.63*u;portrait=float(size.x<1400.)*u;
 p=coord();
 c=night(rot(.162*t)*p+vec2(.184*t,.046*t));
 #ifdef PARADE
 vec2 sol=vec2(-.21-.027*g-.076*u+.197*portrait,.15+.154*g+.107*u);
 c+=sunAt(p-sol,.036+.019*t);
 float k=1.-.48*portrait;
 key=normalize(vec3(-.72,.59,.19));
 body(8,vec2((.26+.411*u)*k,-1.08+.229*g+.134*u),.081*k,.51);
 body(7,vec2((.291+.068*u)*k,-1.23+.82*g-.087*u),.112*k,-.23);
 saturn(vec2((-.721+.545*g-.151*u)*k,-.97+.46*g+.11*u-.096*portrait),(.199+.023*g-.011*u)*k);
 body(5,vec2((1.14-.713*g+.064*u)*k,-.196+.315*g+.036*u-.135*portrait),(.51-.193*g+.033*u)*k,-.29);
 body(3,vec2((-.46+.204*g-.231*u)*k,.26-.25*g+.13*u),(.093+.062*g-.04*u)*k,.54);
 body(2,vec2((.344-.396*g+.094*u)*k,.26-.102*g+.136*u),.058*k,.32);
 body(1,vec2((-.134-.027*g+.064*u)*k,.19+.03*g+.144*u),.028*k,.2);
 key=normalize(vec3(-.36,-.87,-.136+.43*t));
 float r=2.31-1.44*g-.26*u;
 body(4,vec2(.29-.039*g+.131*u,r+.069+.469*g+.058*u),r,.21*t);
 #else
 float z=.232+.55*g+1.022*u;
 float r=1./z;
 vec2 center=vec2(.246-.178*t,-.384+.259*t);
 float a=.57-.31*g-.576*u;
 center=transpose(rot(a))*center*r;
 key=normalize(vec3(-.86,-.67,.445+1.23*(1.-t)));
 c+=sunAt(vec2(p.x+.417,p.y+.369)-vec2(.14*(1.-t),0),.017);
 body(5,center,r,a);
 key=normalize(vec3(-.71,-.81,.018));
 body(9,vec2(.93-.669*g+.086*u-.162*portrait,.927-.29*g-.188*u),.33-.124*u,-.24);
 #endif
 c*=1.-.36*S(.55,1.3,length(p));
 outColor=vec4(c,1.);
}