#version 430
uniform vec2 size;
uniform float grow,unfold;
in vec3 position,normal,local,dims,meta;
out vec3 localPos,N,P;
flat out vec3 scale;
flat out mat3 M;
flat out float type;
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,s,-s,c);}
vec3 spin(vec3 p,float yaw,float tilt,float roll){
 p.xz=rot(yaw)*p.xz;
 p.yz=rot(tilt)*p.yz;
 p.xy=rot(roll)*p.xy;
 return p;
}
void main(){
 float g=grow,u=unfold;
 float mob=size.x<1400.?u:0.;
 float yaw=1.19-1.48*g+1.30*sin(3.14159265*u)-.0*u+.36*u;
 float tilt=.26*(1.-g)-.054+.17*sin(6.283*u);
 float roll=.14*(1.-g)-.088*sin(6.283*u)*sin(3.14159*u);
 float L=.414+.351*u-.34*mob+1.19*(1.-g)*(1.-g);
 vec3 pos=position;
 float aux=meta.z*(.44*(1.-u));
 pos.xy*=1.+meta.z*.14-aux;
 pos.xy=rot(-aux*2.68)*pos.xy;
 P=spin(pos,yaw,tilt,roll);
 P*=L;
 P.xy+=vec2(-.024*g*(1.-u),.045-.043*u);
 float w=1.-P.z*.21;
 gl_Position=vec4(P.xy*2504./size,-.31*P.z,w);
 M=mat3(spin(vec3(1,0,0),yaw,tilt,roll),spin(vec3(0,1,0),yaw,tilt,roll),spin(vec3(0,0,1),yaw,tilt,roll));
 M=M*mat3(rot(meta.x-aux*2.68));
 N=normal;
 localPos=local;
 scale=dims*vec3(1.+meta.z*.14-aux,1.+meta.z*.14-aux,1.);
 type=meta.y;
}
