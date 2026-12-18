
float t;
float ring(float x){
 float bands=.50+.32*n(vec2(78.*x,10.))+.16*n(vec2(415.*x,28.))+.08*sin(1400.*x);
 float d=(.25+.35*S(1.37,1.52,x))*S(1.18,1.27,x)+.4*S(1.50,1.52,x)-.59*S(1.928,1.932,x)+.32*S(2.013,2.025,x);
 d*=1.-S(2.267,2.272,x);
 d+=.4*exp(-abs(x-2.329)*280.);
 d*=1.-.86*exp(-abs(x-2.207)*380.);
 d*=1.-.79*exp(-abs(x-1.959)*130.);
 return d*bands;
}
vec3 moon(vec2 p,float r,vec3 sun,vec3 back){
 vec2 v=p/r;
 float d=length(v);
 vec3 m=vec3(v,sqrt(max(0.,1.-d*d)));
 float rock=fb(14.*m.xy+3.*m.z);
 float l=sat(dot(m,sun));
 return mix((.13+rock)*(vec3(.11,.14,.21)+vec3(1.,.86,.68)*sqrt(l))+.1*power(1.-m.z,3.),back,S(.995,1.008,d));
}
void main(){
 float g=grow,u=unfold;
 t=.38*g+.68*u;
 vec2 p=coord();
 float roll=.77+.28*g-.49*u;
 mat2 twist=rot(roll);
 vec2 center=vec2(.33-.54*g,-.19+.13*g)*(1.-u);
 vec2 q=twist*(p-center);
 float tilt=.47-.19*g+.13*u-.174*sin(pi*u);
 float dist=3.0-.17*g+3.*u;
 vec3 eye=vec3(0.,-sin(tilt),cos(tilt));
 vec3 up=vec3(0.,eye.z,-eye.y);
 vec3 ro=eye*dist;
 vec3 rd=normalize(vec3(q.x,0,0)+up*q.y-eye*(1.97+.16*u));
 vec3 sun=normalize(vec3(-.62,-.54,-.27+.62*g-.27*u));
 vec2 sky=rot(.09*t)*p+vec2(.07*t,0);
 vec3 bg=vec3(.007,.012,.03)+vec3(.045,.1,.19)*power(fb(3.*sky+.6),2.6)+stars(sky,1.34);
 vec3 light=vec3(transpose(twist)*sun.xy,sun.z);
 bg=moon(p-vec2(-.81+.28*u,-.81+.28*u),.065,light,bg);
 bg=moon(p-vec2(.8-.15*u,.89-.44*u),.029,light,bg);
 bg=moon(p-vec2(.2-.45*u,-.88+.23*u),.013,light,bg);
 // Oblate body, a ray to the sun through the rings and layered cloud belts
 vec3 shape=vec3(1.,1.092,1.);
 vec3 a=ro*shape,b=rd*shape;
 float k=dot(a,b)/dot(b,b);
 float H=1.-dot(a-b*k,a-b*k);
 float planet=-k-sqrt(max(0.,H)/dot(b,b));
 vec3 point=ro+planet*rd;
 vec3 norm=normalize(point*shape*shape);
 float cosL=dot(norm,sun),mu=sat(-dot(rd,norm));
 float rim=exp(-abs(H)*67.)+.33*exp(-abs(H)*13.);
 vec3 c=bg+vec3(.63,.78,1.)*rim*sat(cosL+.24);
 if(H>0.){
    float lat=asin(clamp(point.y*1.092,-1.,1.));
    vec2 wind=rot(t*(1.1+.22*sin(14.*lat)))*point.xz;
    float turbulence=fb(vec2(wind.x*8.+wind.y*12.,lat*100.+wind.y));
    float l=lat+.003*(turbulence-.5);
    float band=n(vec2(l*9.,7.))*.33+n(vec2(l*37.,4.))*.29+n(vec2(l*152.,59.))*.11+.2*cos(l*10.);
    vec3 albedo=mix(vec3(.37,.45,.54),vec3(.95,.666,.366),S(-.2,.52,band));
    albedo=mix(albedo,vec3(1.,.932,.76),sat(band+.06+.17*cos(17.*l)));
    albedo=mix(albedo,vec3(.32,.44,.53),S(.72,1.46,abs(l)));
    albedo*=.92+.135*turbulence+.06*n(vec2(l*369.,5.6));
    float sunR=length(point.xz-point.y*sun.xz/sun.y);
    float shadow=point.y>0.?1.-.84*ring(sunR):1.;
    vec3 surf=albedo*(vec3(.043,.056,.09)+sqrt(sat(cosL))*shadow*vec3(1.,.97,.94));
    surf+=power(1.-mu,3.)*vec3(.59,.79,1.)*(.06+sat(cosL+.2)*.74);
    surf+=vec3(.11,.14,.195)*exp(-abs(lat-.19)*4.)*sat(-cosL+.15);
    c=mix(c,surf,S(0.,.004,H));
 }
 float along=-ro.y/rd.y;
 vec3 pos=ro+rd*along;
 float rr=length(pos.xz);
 if(along>0. && (H<=0.||along<planet) && rr<2.39 && rr>1.17){
    float width=clamp(.0004/(abs(rd.y)+.015),.0002,.009);
    float d=0.;
    for(int j=0;j<7;j++) d+=ring(rr+width*float(j-3)/3.)/7.;
    float shade=dot(sun,pos)<0.?S(.94,1.019,length(cross(sun,pos))):1.;
    float icy=n(rot(t*1.7/pow(rr,1.5))*pos.xz*590.);
    vec3 color=mix(vec3(.53,.57,.60),vec3(1.,.9,.76),S(1.35,1.82,rr))*(.33+.69*d+.23*icy);
    color=mix(color,vec3(.79,.81,.82)*(.33+.67*d+.23*icy),S(1.935,2.02,rr));
    color*=mix(vec3(.06,.08,.16),vec3(1.),shade);
    c=mix(c,color,sat(d*1.65));
 }
 // Keplerian trajectories of foreground ice fragments near the outer edge.
 for(int i=0;i<42;i++){
    vec4 h=texelFetch(randTex,ivec2(i,41),0);
    float r=2.14+.26*h.y;
    float theta=(h.x-.5)*1.8+(t-.45)*1.87*pow(2.31/r,1.5);
    vec3 rock=vec3(sin(theta)*r,-.025-.092*h.z,cos(theta)*r);
    float depth=dist-dot(rock,eye);
    vec2 ctr=vec2(rock.x,dot(rock,up))*(1.97+.16*u)/depth;
    float radius=(.00046+.0045*power(h.w,3.))/depth;
    if(length(ctr-q)<2.*radius) c=moon(q-ctr,radius,sun,c);
 }
 c*=1.-.26*S(.5,1.3,length(p));
 finish(c);
}
