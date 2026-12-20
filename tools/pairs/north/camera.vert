#version 430
uniform vec2 size;
uniform float grow,unfold;
uniform sampler2D vista;
out vec2 src;
out float lod;
float G(vec2 p){return exp(-dot(p,p));}
float s(float a,float b,float v){return smoothstep(a,b,v);}
mat2 rot(float a){float c=cos(a),b=sin(a);return mat2(c,b,-b,c);}
void main(){
 float g=grow,u=unfold,wide=size.x>1400.?1.:0.,mobile=wide==0.?u:0.;
 vec2 p=vec2(gl_VertexID%337,gl_VertexID/337)/168.-1.;
 vec2 wh=vec2(textureSize(vista,0));
 float scale,z,base,orbit,roll;
 vec2 center;
 #if MODE==1
  scale=54.*exp(.685*g+1.754*u+.294*mobile);
  vec2 light=vec2(663,767);
  center=light+vec2(-7.*(1.-g)+-1.*g,9.*(1.-g)-4.*g)+vec2(-49.,-141.)*u*u;
  center+=vec2(12.,-11.)*sin(u*3.14159);
  roll=.094*(1.-g)-.053*sin(3.14159*u);
 #elif MODE==2
  scale=21.*exp(.78*g+2.659*u-.056*mobile);
  vec2 eye=vec2(687.5,354.5);
  center=eye+vec2(3.3,-1.7)*(1.-g)+vec2(-1.,1.)*g;
  center.x+=43.*smoothstep(.24,.58,u)-134.*pow(u,3.8)+117.*mobile*mobile*mobile;
  center.y+=299.*pow(u,3.04);
  roll=.081*(1.-g)-.028*sin(3.14159*u);
 #else
  scale=645.-34.*g-194.*u;
  center=vec2(595.+38.*u,654.-49.*u);
  roll=-.016*(1.-g)+.048*sin(3.14159*u);
 #endif
 vec2 delta=p*vec2(1.13,1.22)*scale;
 src=clamp(center+delta,vec2(.1,-400.),wh+vec2(-.1,400.));
 delta=src-center;
 #if MODE==1
  vec2 q=src-vec2(662,768);
  float car=s(1.18,.79,length((src-vec2(611,818))/vec2(366,161)))+s(1.15,.84,length((src-vec2(664,668))/vec2(209,102)))+s(1.1,.80,length((src-vec2(676,559))/vec2(240,89)));
  float cx=s(717.,957.,src.x);
  z=mix(-.51,.17+.28*cx,clamp(car+s(755.,957.,src.y),0.,1.));
  z-=.15*G(q/vec2(62.,70.))+.05*G(q/vec2(32.,29.));
  z+=.36*s(960.,1312.,src.y);
  z+=.58*s(984.,1225.,src.x)*s(490.,820.,src.y);
  float par=sin(u*3.14159);
  delta+=vec2(41.,-8.)*par*z;
  delta+=vec2(-8.,3.)*(1.-g)*(z+.024);
  base=1.-.068*z*par;
 #elif MODE==2
  vec2 q=src-vec2(732,365);
  float head=G(q/vec2(143,159));
  float muzzle=G((q-vec2(0,81))/vec2(55,51));
  float body=G((src-vec2(483,625))/vec2(301,214));
  z=head*.66+muzzle*.35+body*.45+.32*s(944.,1207.,src.y);
  float turn=sin(3.14159*u);
  delta+=vec2(-21.,3.)*(z-.622)*turn;
  delta+=vec2(-2.,-3.)*head*sin(u*6.28);
  // Rigid skull and snout pivot about the neck; taper across the ruff.
  float neck=s(1.14,.58,length((src-vec2(727.,340.))/vec2(177.,228.)));
  float look=s(.27,.58,u)*(1.-s(.61,.97,u));
  float lift=s(.48,.86,u);
  vec3 local=vec3(q-vec2(0.,87.),-.62*(99.*head+129.*muzzle));
  vec3 moved=local;
  moved.xz=rot(.128*look)*moved.xz;
  moved.yz=rot(.073*(1.-lift)*s(.32,.54,u))*moved.yz;
  delta+=(moved.xy-local.xy)*neck;
  z-=(moved.z-local.z)*.0027*neck;
  base=1.-.032*turn*z;
 #else
  z=s(.23,1.12,length((src-vec2(672,581))/vec2(630,714)));
  z+=.38*s(861.,1250.,src.y);
  delta+=vec2(20.*sin(u*3.14159),-26.*u)*z;
  base=1.-.31*u*z;
 #endif
 lod=log2(scale/1252.);
 gl_Position=vec4((rot(roll)*delta/scale)*2504./size,0.,base);
}