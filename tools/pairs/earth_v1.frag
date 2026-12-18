
// View-space spherical shells. Units: one terrestrial radius.
uniform sampler2D day,cities,weather;
vec3 east,south,front;
vec2 project(vec3 w){
 vec3 v=east*w.x+south*w.y+front*w.z;
 return vec2(.5+atan(v.x,v.z)/(2.*pi),.5-asin(clamp(v.y,-1.,1.))/pi);
}
vec3 exposed(vec3 x){return 1.-exp(-max(x,vec3(0.)));}
void main(){
 float g=grow,u=unfold,t=.37*g+.63*u;
 vec2 p=coord();
 float R=3.21-.97*g-.94*u;
 vec2 center=vec2(-1.06+.81*g-.12*u,R-.22-.115*g-.12*u);
 vec2 q=p-center;
 float D=1.244+.118*g+.385*u;
 float f=R*sqrt(D*D-1.);
 vec3 ro=vec3(0.,0.,D),rd=normalize(vec3(q,-f));
 float lat=radians(29.-4.*t),lon=radians(2.+23.*t);
 front=vec3(sin(lon)*cos(lat),sin(lat),cos(lon)*cos(lat));
 east=vec3(cos(lon),0.,-sin(lon));
 south=cross(east,front);
 float roll=-.55+.58*t;
 vec3 tmp=cos(roll)*east+sin(roll)*south;
 south=cos(roll)*south-sin(roll)*east;east=tmp;
 float k=-dot(ro,rd);
 vec3 foot=ro+k*rd;
 float h=length(foot)-1.;
 float wid=fwidth(h);
 vec3 N=normalize(foot-rd*sqrt(max(0.,-h*(2.+h))));
 float mu=sat(-dot(N,rd));
 vec2 pole=normalize(vec2(.66-.352*t,-.8));
 float z=-1.52+.54*g+.624*u;
 vec3 sun=normalize(vec3(pole,z));
 float l=dot(N,sun);
 float lh=dot(normalize(foot),sun);
 float dayfac=S(-.13,.205,l);
 vec3 c=vec3(.001,.002,.006)+stars(p+vec2(-.3,.24)*t,.66)+vec3(.019,.032,.069)*pow(fb(p*2.7+.4),2.);
 vec2 uv=project(N);
 vec3 base=texture(day,uv,-.38).rgb;
 vec3 night=texture(cities,uv,-.65).rgb;
 vec3 glow=textureLod(cities,uv,3.).rgb;
 float sea=S(.01,.055,base.b-base.r);
 float hot=max(0.,night.r-.5*night.b-.034);
 float warm=max(0.,glow.r-.45*glow.b-.032);
 vec3 lamps=(vec3(2.4,1.02,.29)*hot+vec3(1.,.36,.063)*warm)*1.36;
 lamps+=vec3(.7,.57,.45)*pow(sat(hot*1.6),2.);
 vec3 H=normalize(sun-rd);
 float spec=pow(sat(dot(N,H)),118.);
 float water=sea*(.8+1.6*pow(1.-mu,4.));
 vec3 land=mix(base*vec3(.54,.727,.95),vec3(.002,.059,.148)+base*vec3(.36,.48,.64),sea);
 vec3 blue=vec3(.05,.27,.68);
 vec3 amb=vec3(.004,.012,.033)+vec3(.095,.215,.425)*night.b;
 vec3 dusk=vec3(.73,.241,.045)*exp(-abs(l)*13.);
 vec3 direct=mix(vec3(1.34,.42,.14),vec3(1.,1.04,1.1),S(.0,.24,l));
 vec3 ground=amb+lamps*(1.-S(-.158,.032,l));
 ground+=land*(.104*dayfac+1.17*sqrt(sat(l))*direct);
 ground+=water*spec*direct*S(-.03,.12,l);
 // Separated weather layer with a solar projection onto land and ocean.
 float cloudHeight=.00215;
 vec3 P=normalize(foot-rd*sqrt(max(0.,(cloudHeight-h)*(2.+cloudHeight+h))));
 vec2 cu=project(P)+vec2(-.0014*t,0.);
 vec2 shift=project(normalize(N+sun*cloudHeight/max(l,.072)))-uv;
 float cov=texture(weather,cu,-.52).r;
 float wisps=texture(weather,cu+vec2(.34,-.106),-.46).r;
 cov=max(cov,wisps*.64);
 float shape=fb(cu*2860.);
 float micro=fb(cu*8900.+21.);
 float density=sat(cov*(.67+.63*shape)+(micro-.49)*.28*S(.15,.55,cov));
 float shadow=texture(weather,uv+shift+vec2(-.0014*t,0.)).r;
 float shade=max(texture(weather,cu+.19*shift).r,.64*texture(weather,cu+.19*shift+vec2(.34,-.106)).r);
 shadow=max(shadow,.64*texture(weather,uv+shift+vec2(-.0014*t,0.)+vec2(.34,-.106)).r);
 float light=S(-.028,.105,l+.19*(density-shade)+.10*(micro-.48));
 float rim=exp(-abs(l+.004)*19.);
 vec3 clouds=vec3(.017,.041,.086)+.095*blue+lamps*.22;
 clouds+=vec3(1.,.97,.94)*direct*(.09*dayfac+light*(.34+.77*sqrt(sat(l))))*(.71+.84*(density-shade)+.53*micro);
 clouds+=vec3(1.15,.46,.213)*rim*(.16+light*.81);
 ground*=1.-.56*shadow*dayfac;
 ground=mix(ground,clouds,sat(density*1.28));
 float edge=pow(1.-mu,3.8);
 ground+=blue*(.07*dayfac+edge*(.35+.63*dayfac))+.065*dusk;
 ground+=vec3(.096,.23,.48)*pow(1.-mu,1.5)*dayfac;
 c=mix(c,ground,1.-S(-wid*.55,wid*.55,h));
 // Tangent optical depth, warm forward scattering and blue high-altitude limb.
 vec2 s=p-(center+pole*R);
 float dist=length(s);
 float sunbeam=exp(-dist*2.);
 float exitLight=S(-.22,.09,lh);
 
 float limb=exp(-abs(h)*250.);
 c+=vec3(.046,.41,1.26)*(.34+exitLight*.93)*exp(-abs(h-.004)*183.);
 c+=vec3(.12,.42,1.1)*(.14+.24*exitLight)*exp(-abs(h-.003)*48.);
 c+=vec3(1.,.53,.17)*limb*(.19+sunbeam)*exitLight;
 c+=vec3(.46,.19,.05)*exp(-abs(h-.012)*1350.)*(1.-exitLight);
 float rise=S(-.065,.07,lh);
 c+=vec3(1.,.61,.28)*rise*(5.65*exp(-dist*30.)+.55*exp(-dist*5.7)+.21*exp(-dist*2.5));
 c+=vec3(3.2,2.1,1.3)*rise*exp(-abs(s.y+.16*s.x)*390.-abs(s.x)*8.);
 c*=1.-.22*S(.45,1.38,length(p));
 finish(exposed(c*1.37));
}