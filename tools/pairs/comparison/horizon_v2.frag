
// Inverse radius Schwarzschild ray orbit. Each crossing samples a rotating layer.
float fractal(vec2 p){
 float s=0.,a=.53;
 for(int k=0;k<8;k++){s+=a*n(p);p=rot(.94)*p*2.057+14.2;a*=.517;}
 return s;
}
vec3 sky(vec2 p){
 vec2 v=rot(-.47)*p;
 float f=fractal(v*2.8+9.);
 float d=fractal(v*5.2+vec2(f,f*.34)*2.);
 float gas=fractal(v*vec2(12.,19.)+d*2.);
 float lane=exp(-abs(v.y+.52+.37*(f-.5)+.1*(gas-.54))*3.);
 vec3 milky=mix(vec3(.048,.089,.19),vec3(.27,.171,.096),S(.43,.69,d));
 float dust=1.-.89*S(.5,.71,gas+.36*(d-.55));
 vec3 base=milky*pow(d+.14,3.)*lane*dust;
 vec3 lights=stars(v,1.56);
 return base+vec3(.0009,.0015,.004)+lights*lights*(.24+2.*lane);
}
vec3 gas(float r,vec3 pos,float t,float dir,float layer,out float opacity){
 float radius=log(r/2.63);
 vec2 z=normalize(pos.xz);
 float orbital=2.36*t*pow(3.3/r,1.37);
 vec2 p=rot(orbital+.6*radius+.017*layer)*z;
 vec2 m=vec2(23.*radius,9.*p.x+3.*p.y);
 vec2 w=p*8.6+vec2(radius*6.7,1.3*radius);
 float swirl=fractal(w+.18*layer);
 float thread=fractal(vec2(29.*radius+swirl*1.7,p.y*4.-3.*p.x));
 float row=radius+swirl*.051+thread*.024;
 float cells=fractal(vec2(row*112.,p.y*47.+22.*p.x)+4.*swirl);
 float haze=fractal(vec2(row*35.,p.y*12.+p.x*16.)+2.9*cells);
 float ribs=fractal(vec2(row*109.,p.x*8.+p.y*4.)+.7*swirl);
 float fine=fb(vec2(row*517.,p.x*16.-p.y*4.)+.91*ribs);
 float foam=fb(w*3.+vec2(swirl*3.1,ribs*.95));
 float annulus=fb(vec2(10.4*radius+swirl*.32,3.8+p.x*.72));
 float k=1.24*swirl+1.67*thread+1.18*ribs+.62*fine+1.33*cells+1.46*haze+1.42*foam+1.14*annulus;
 float raw=clamp(exp((k-5.67)*2.32),.027,6.);
 float ramp=S(2.6,3.48,r)*(1.-S(11.,23.,r));
 float edge=exp(-abs(r-2.95)*9.);
 float beam=pow(1.+dir*.425*sqrt(2.74/r),-2.7);
 float temp=pow(3.3/r,1.47)*sqrt(beam)*(.65+.44*thread+.27*raw);
 vec3 tint=mix(vec3(.72,.108,.023),vec3(1.,.373,.117),S(.08,.81,temp));
 tint=mix(tint,vec3(1.,.773,.551),S(.61,1.76,temp));
 float light=(.043+raw)*pow(3.42/r,2.52)*beam;
 opacity=sat((.24+.74*pow(raw,.34))*ramp+.59*edge);
 return tint*(light*ramp+.64*edge*beam);
}
void main(){
 float g=grow,u=unfold,t=.39*g+.61*u;
 vec2 xy=coord();
 float R=.11+.094*g+.151*u;
 vec2 p=rot(.86-.35*g-.35*u)*(xy-vec2(.045*(1.-t),.085-.067*t));
 float b=max(.00001,length(p)*2.5980762/R);
 vec2 dir=normalize(p+1.e-9);
 float tilt=.53-.301*g-.154*u;
 vec3 eye=vec3(0.,sin(tilt),cos(tilt)),axis=vec3(dir.x,-dir.y*eye.z,dir.y*eye.y);
 float angle=atan(eye.y,-axis.y),inv=0.,v=1./b;
 float trans=1.,phi=0.;
 vec3 lit=vec3(0.);
 const float ds=.043;
 float escape=0.;
 for(int k=0;k<248;k++){
    float prev=inv;
    float acc=inv*(1.5*inv-1.);
    inv+=ds*(v+.5*ds*acc);
    v+=.5*ds*(acc+inv*(1.5*inv-1.));
    if(phi+ds>=angle){
       float radius=1./max(.00001,mix(prev,inv,(angle-phi)/ds));
       if(radius>2.58 && radius<23.){
          vec3 pos=eye*cos(angle)+axis*sin(angle);
          float alpha;
          vec3 src=gas(radius,pos,t,dir.x,0.,alpha);
          float dh=.008/max(.067,abs(axis.y)+eye.y);
          float tick=v*radius*dh;
          for(int l=-1;l<=1;l+=2){
             float al,off=float(l);
             float r2=clamp(radius*(1.+off*tick),2.58,23.);
             vec3 gas2=gas(r2,pos,t,dir.x,off,al);
             src+=gas2*.205;
             alpha=max(alpha,.55*al);
          }
          lit+=trans*src*(angle>pi?.64:1.);
          trans*=1.-.956*alpha;
       }
       angle+=pi;
    }
    phi+=ds;
    if(inv<=0.){escape=phi+inv*b;break;}
    if(inv>=1.||trans<.025)break;
 }
 float x=b/2.5980762;
 vec2 map=xy+dir*(.18*(escape-pi)-.15)+vec2(.14*t,.12*t);
 vec3 base=sky(map)*trans*S(1.09,1.85,x);
 float lens=exp(-abs(x-1.)*7.);
 float arc=exp(-abs(x-1.004)*215.);
 float lhs=1.-.64*dir.x;
 lit+=vec3(1.,.394,.087)*(.018*lens+0.54*arc+.031*exp(-abs(x-1.)*47.))*lhs;
 lit+=vec3(.98,.57,.28)*.013*exp(-abs(p.y)/(R*.5))*S(.95,1.36,x)*lhs;
 vec3 c=base*.74+lit*.638;
 c*=1.-.51*S(.41,1.32,length(xy));
 outColor=vec4(clamp(c,0.,14.),1.);
}