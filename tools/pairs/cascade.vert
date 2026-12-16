#version 430
uniform vec2 size;
uniform float grow,unfold;
in vec3 pos;
out vec3 world,material;
out vec3 normal;
mat2 turn(float a){return mat2(cos(a),sin(a),-sin(a),cos(a));}
vec3 sheet(float u,float v,float z){
    float f=unfold,g=grow;
    float phase=5.1*u+2.56*v-4.9*g-2.95*f;
    float crest=sin(phase)+.36*sin(1.7*phase+2.9*v);
    vec2 p=vec2(u+.063*sin(v*4.38-3.1*g+.75*u)+.05*sin(2.33*v+1.6*g),v);
    p=turn(-.97+.16*g-.37*f)*p;
    vec2 origin=vec2(.115,-.105);
    vec2 d=p-origin;
    float r=sqrt(dot(d,d)+.0016);
    float sink=exp(-3.14*r*r);
    float twist=4.85*f*exp(-2.20*r);
    p=origin+turn(twist)*d;
    float h=.123*crest+.068*cos(3.2*v-1.6*u+2.46*g)+.071*z;
    h+=f*(.175*sin(5.8*r+.36)-.70*sink-.134*exp(-44.*r*r));
    return vec3(p,h);
}
void main(){
    float u=.066*(float(gl_InstanceID)-29.+pos.x);
    vec3 p=sheet(u,pos.y,pos.z);
    vec3 du=sheet(u+.001,pos.y,pos.z)-sheet(u-.001,pos.y,pos.z);
    vec3 dv=sheet(u,pos.y+.001,pos.z)-sheet(u,pos.y-.001,pos.z);
    normal=normalize(cross(du,dv));
    world=p;material=vec3(pos.x,pos.z,u);
    float w=1.-.29*p.z;
    gl_Position=vec4((p.xy+vec2(.08,-.09)*p.z)*vec2(2520.,-2520.)/size,-p.z*.65,w);
}