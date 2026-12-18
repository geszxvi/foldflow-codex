
// View in units of equatorial radii. y increases southward.
uniform sampler2D spectrum,moon;
vec3 lunar(vec3 c,vec2 v,vec3 sun,float t){
    float r=dot(v,v);
    if(r>1.03)return c;
    vec3 n=vec3(v,sqrt(max(0.,1.-r)));
    vec2 uv=vec2(.788-.056*t+atan(v.x,n.z)/(2.*pi),.5+asin(clamp(v.y,-1.,1.))/pi);
    float rock=textureLod(moon,uv,1.42).r;
    float l=dot(sun,n)+(rock-.57)*.37;
    vec3 lit=mix(vec3(.091,.118,.165)*(.6+.4*n.z),vec3(.90,.90,.86)*pow(sat(l),.44),S(-.02,.04,l));
    return mix(c,lit*clamp(1.+(rock-.57)*1.78,.23,1.6),1.-S(.98,1.02,r));
}
vec3 profile(float r,float dr){
 float x=mix(3752.,11065.,(r-1.526)/.744);
 vec3 a=textureLod(spectrum,vec2(clamp(x/12126.,0.,1.),.5),max(0.,log2(max(.01,dr*9700.))-.6)).rgb;
 return a*S(1.207,1.255,r)*(1.-S(2.340,2.351,r));
}
vec3 sky(vec2 p){
 vec2 v=rot(.68)*p;
 float st=fb(v*2.+4.);
 return vec3(.002,.004,.012)+stars(v,1.14)*(.36+.83*st)+vec3(.085,.124,.194)*pow(st,2.)*exp(-abs(v.x+v.y*.16-.54)*2.);
}
void main(){
 float g=grow,u=unfold,t=.31*g+.69*u;
 vec2 p=coord()*vec2(1.,-1.);
 float roll=.49+.47*g-.29*u;
 vec2 q=rot(roll)*(p-vec2( .62-.397*g-.213*u,-.47+.37*g+.10*u));
 float elev=.19+.103*g+.049*u;
 vec3 eye=vec3(0.,-sin(elev),cos(elev));
 vec3 down=vec3(0.,eye.z,-eye.y);
 float dist=4.15+1.67*g+3.61*u;
 vec3 ro=eye*dist;
 float focal=4.04;
 vec3 rd=normalize(vec3(q.x,0,0)+q.y*down-focal*eye);
 float phi=-1.97+1.18*t;
 vec3 sun=vec3(sin(phi)*.979,-.212,cos(phi)*.979);
 vec3 c=sky(p+vec2(.12*t,.06*t));
 vec3 scale=vec3(1.,1.108,1.);
 vec3 a=ro*scale,b=rd*scale;
 float near=-dot(a,b)/dot(b,b);
 vec3 tangent=a+near*b;
 float h=1.-dot(tangent,tangent);
 float hit=near-sqrt(max(0.,h)/dot(b,b));
 vec3 w=ro+hit*rd;
 vec3 norm=normalize(w*scale*scale);
 float nd=dot(sun,norm),mu=sat(-dot(rd,norm));
 float fringe=fwidth(h);
 float irr=1.-S(-.2,.88,-nd);
 float r=length(w.xz-w.y*sun.xz/sun.y);
 float fw=fwidth(r);
 vec3 pen=profile(r,fw*1.35);
 vec3 halo=vec3(.39,.66,1.)*(.44*exp(-abs(h)*140.)+.18*exp(-abs(h)*16.)+.075*exp(-abs(h)*4.))*sat(nd+.15);
 if(h>-fringe){
    float lat=asin(clamp(w.y*1.108,-1.,1.));
    float lon=atan(w.x,w.z)-.25*t;
    vec2 fluid=vec2(23.*lon,lat*51.);
    vec2 warp=vec2(fb(fluid*.56),fb(fluid*.9+34.))-.5;
    float jet=fb(fluid+warp*2.);
    float l=lat+.0072*(jet-.5)+.004*warp.y;
    for(int i=0;i<14;i++){
       vec4 seed=texelFetch(randTex,ivec2(i,41),0);
       vec2 delta=vec2(lon-.93+2.52*seed.x,lat-.85+1.6*seed.y)*vec2(.34,1.);
       float f=length(delta)*mix(33.,125.,seed.z);
       float rolloff=exp(-f*f);
       l+=.62*rolloff*delta.x;
       jet+=rolloff*(.53-.29*sin(f*12.+atan(delta.x,delta.y)*2.));
    }
    float bands=.099*(n(vec2(l*155.,72.))-.5)+.036*(n(vec2(l*410.,32.))-.5)+.038*sin(33.*l+.8);
    float v=.56+.24*cos(11.*l+.6)+.14*sin(l*29.)+.28*(n(vec2(29.*l,13.))-.5);
    vec3 base=mix(vec3(.64,.435,.259),vec3(1.,.876,.649),v);
    base=mix(base,vec3(.625,.635,.582),S(.43,1.4,abs(l)));
    base=mix(base,vec3(.34,.48,.576),S(.13,.74,l)*.89);
    base*=1.+bands+.126*(jet-.5)+.066*(fb(fluid*6.)-.5);
    base+=.14*exp(-abs(l+.051)*12.);
    float sh=w.y>0.?1.-.98*S(.028,.76,pen.g):1.;
    float direct=pow(sat(nd),.52)/(max(.52,.56+.42*mu));
    float glow=sat(.5+.5*norm.z)*exp(-abs(lat-.22)*2.9);
    vec3 lit=base*(vec3(.894,.902,.918)*direct*(.04+.96*sh)+vec3(.157,.209,.31)*glow);
    lit+=base*vec3(.085,.108,.142)*exp(-abs(nd)*7.);
    lit+=mix(vec3(.38,.57,.91),vec3(.97,.89,.73),sat(nd*1.8))*pow(1.-mu,3.8)*(.009+.49*sat(nd+.05));
    c=mix(c,lit,S(-fringe*.45,fringe*.55,h));
 }
 c+=halo;
 float d=-ro.y/rd.y;
 vec3 plane=ro+d*rd;
 float rad=length(plane.xz),dd=fwidth(rad);
 vec3 ice=profile(rad,dd);
 if(d>0. && (h<0.||d<hit) && rad>1.17 && rad<2.39){
    vec3 ray=sun*scale,pos=plane*scale;
    float b2=length(pos-ray*min(0.,dot(ray,pos)/dot(ray,ray)));
    float sh=S(.973,1.027,b2);
    float alpha=S(.022,.76,ice.g);
    float glitter=n(rot(.013*t/pow(rad,1.5))*plane.xz*1050.);
    vec3 light=mix(vec3(.108,.14,.212),vec3(1.04,1.036,1.089),sh);
    ice=mix(ice,vec3(ice.g)*vec3(.954,1.,1.064),.63*S(1.912,2.14,rad));
    vec3 rc=(ice+ice*(glitter-.5)*.045)*light;
    c=c*(1.-alpha)+rc*(.74+.26*alpha);
 }
 vec3 key=vec3(transpose(rot(roll))*vec2(sun.x,dot(sun,down)),dot(sun,eye));
 c=lunar(c,(p-vec2(-.71+.14*t,-.855+.296*t))/(.095-.032*t),key,t);
 c=lunar(c,(p-vec2(.74-.19*t,.34+.21*t))/.016,key,t);
 float flare=length(tangent-normalize(sun-b*dot(sun,b)/dot(b,b)));
 c+=vec3(.98,.793,.57)*(.87-.77*t)*(1.2*exp(-flare*46.)+.37*exp(-flare*8.)+.19*exp(-flare*2.9));
 c*=1.-.169*S(.56,1.25,length(p));
 finish(c/(1.+.22*max(c-.72,vec3(0.))));
}