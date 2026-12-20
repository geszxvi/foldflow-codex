#version 430
uniform vec2 size;
uniform float grow,unfold;
in vec3 P;
in vec2 rim,norm;
in vec3 center;
in vec4 param;
out vec3 localPos,worldNormal;
out vec2 edge;
flat out vec4 noiseSeed;
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,s,-s,c);}
vec3 spin(vec3 p,vec3 a){
 p.xz=rot(a.x)*p.xz;p.yz=rot(a.y)*p.yz;p.xy=rot(a.z)*p.xy;return p;
}
void main(){
 float u=unfold,g=grow;
 vec2 v=center.xy;
 float rad=length(v);
 float small=param.w;
 float dt=max(0.,u-.087*rad);
 vec2 dir=normalize(v);
 float amp=dt*(.50+1.53*dt);
 float speed=mix(.81+param.x*.85,.35+1.59*param.y,small);
 float run=dt*dt*1.51+dt*.66;
 vec3 angle=vec3(dir.x,dir.y,param.z-.5)*vec3(-1.,-1.,2.)*run*(.78+1.36*param.y);
 angle+=3.8*small*run*vec3(param.xyz-.5);
 vec3 m=vec3(v,.5*center.z);
 vec3 pos=spin(P-m,angle)+m;
 pos.xy+=dir*amp*speed;
 pos.y+=dt*dt*.21;
 pos.z-=dt*(.53+.89*param.z);
 if(small>.5){
   pos.xy+=(param.xy-.5)*dt*.61;
   pos.z+=.13-dt*param.x*.44;
   if(u<.008||u>.77){gl_Position=vec4(3,3,3,1);return;}
 }
 float eye=1.44-.44*g-1.09*u+pos.z;
 float yaw=.092*(1.-g)-.085*u;
 vec2 place=rot(yaw)*(pos.xy+vec2(.04,-.069)*(1.-g));
 gl_Position=vec4(place*2504./size,eye-.091,eye);
 localPos=P;
 worldNormal=spin(mix(vec3(0,0,-1),vec3(norm,0),rim.y),angle);
 edge=rim;
 noiseSeed=param;
}