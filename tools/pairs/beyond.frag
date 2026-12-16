#version 430
uniform vec2 size;
uniform sampler2D gate,city;
uniform float grow,unfold;
out vec4 result;
float sat(float x){return clamp(x,0.,1.);}
float hash(vec2 p){vec3 a=fract(p.xyx*vec3(.1031,.103,.0973));a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
float noise(vec2 p){
 vec2 a=floor(p),u=fract(p);u=u*u*(3.-2.*u);
 return mix(mix(hash(a),hash(a+vec2(1,0)),u.x),mix(hash(a+vec2(0,1)),hash(a+1.),u.x),u.y);
}
float motes(vec2 p,float t,float layer){
 vec2 a=p*vec2(17.,14.)+vec2(t*.35+layer,-t*1.72);
 vec2 id=floor(a);
 float h=hash(id+layer);
 vec2 j=.22+.55*vec2(h,hash(id-21.))+.11*sin(t*3.+vec2(12.,15.)*h);
 float d=distance(fract(a),j);
 return exp(-d*d/(.00036+.005*h*h))*max(0.,sin(35.*h+4.*t))*(.21+.79*h);
}
float falls(vec2 uv, vec2 start, float height, float width, float t){
 vec2 d=(uv-start)/vec2(width,height);
 float mask=(1.-smoothstep(.2,1.,abs(d.x)))*smoothstep(0.,.1,d.y)*(1.-smoothstep(.65,1.,d.y));
 return mask*(noise(vec2(d.x*7.,d.y*15.-9.*t))-.47);
}
float birds(vec2 p,float t){
 float cov=0.;
 for(int i=0;i<11;++i){
  float k=float(i);
  float h=hash(vec2(k,5.));
  vec2 q=p-vec2(-.76+.98*t+h*.47,.11+.31*h+.13*t+.042*sin(k*3.+t*3.1));
  float s=.006+.010*h;
  float wing=abs(q.x)/s;
  float y=s*(sin(wing*2.7)*.34+(.52*cos(k*8.+t*(28.+8.*h))-.23)*wing);
  cov=max(cov,(1.-smoothstep(s*.046,s*.125,abs(q.y-y)))*(1.-smoothstep(.65,1.,wing)));
 }
 return cov;
}
void main(){
 vec2 uv=(gl_FragCoord.xy-.5*size)*vec2(1.,-1.)/1260.;
 float g=grow,f=unfold;
 float t=.66*g+1.66*f;
 float a=abs(uv.x);
 float gap=.002+.020*g*g+.76*f;
 // Perspective ray from the dollying camera to the front and back faces of the gate.
 float cam=2.92-.46*g-3.54*f*f*f;
 float center=.034*(1.-g)-.044*g+.055*f;
 vec2 ray=uv*.38;
 vec2 hit=vec2(abs(ray.x),ray.y)*cam+vec2(0.,center);
 float x=hit.x-gap;
 vec2 tc=vec2(.5+sign(uv.x)*x/2.09,.5-hit.y/2.32);
 vec3 stone=textureLod(gate,tc,0.).rgb;
 float h=dot(stone,vec3(.25,.62,.13));
 float light=exp(-abs(length(vec2(x,hit.y-.09))-(g*1.24-.08))/.108);
 stone*=.60+.30*g;
 stone+=vec3(1.,.55,.18)*light*(.12+1.1*h);
 stone+=vec3(1.,.58,.22)*(.22+.77*g)*exp(-max(x,0.)*4.5)*(.08+.52*h);
 if(x<.016){
   float side=smoothstep(.001,.013,x);
   stone=mix(vec3(.94,.58,.21)*(.43+.57*h),stone,side);
 }
 // City plate at infinity, flying dust in the threshold, spray and birds beyond it.
 vec2 q=uv*(1.009-.107*f)+vec2(.04*(1.-f),-.024*(1.-f));
 vec2 sky=vec2(.5+q.x*.548,.5-q.y*.496);
 vec3 land=textureLod(city,sky,0.).rgb;
 float water=falls(sky,vec2(.532,.422),.38,.023,t)+falls(sky,vec2(.336,.504),.26,.023,t)+falls(sky,vec2(.653,.493),.21,.015,t)+falls(sky,vec2(.75,.49),.19,.018,t);
 land+=vec3(.85,.96,1.)*.37*water;
 float mist=noise(q*vec2(4.,8.)-t*vec2(.48,.08))*.63+.37*noise(q*vec2(12.,21.)+vec2(-t,.15*t));
 land=mix(land,vec3(.92,.784,.644),.31*mist*smoothstep(.18,.65,-q.y));
 land*=1.-.84*birds(q,f);
 float exposure=exp(-7.3*f);
 land=mix(land,vec3(1.,.888,.62),.82*exposure);
 vec3 col=mix(land,stone,smoothstep(-.00075,.00075,x));
 float edge=abs(x);
 vec3 beam=vec3(1.,.62,.26);
 float open=(.11+.68*g)*exp(-2.6*f);
 float rays=noise(vec2(3.*atan(hit.y+.04,.15+edge),t*.48));
 col+=beam*open*(.77*exp(-edge/.013)+.4*exp(-edge/.098)+(.15+.34*rays)*exp(-edge/.32));
 col+=vec3(1.,.87,.52)*open*exp(-edge/.003);
 col+=vec3(1.,.76,.46)*(motes(uv*(1.11-.42*f),t,11.)+.57*motes(uv*1.9,t,6.))*(.48+.38*g)*exp(-1.85*f);
 col*=1.-.48*smoothstep(.41,1.,uv.y);
 col*=1.-.23*smoothstep(.67,1.33,length(uv));
 result=vec4(clamp(col,0.,1.),1.);
}