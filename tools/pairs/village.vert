#version 430
uniform float g,u;
in vec3 position,color;
out vec3 world,material;
out float depth;
void main(){
    float a=-.47+.314*g+.246*u;
    vec3 cam=vec3(sin(a),0,cos(a))*(14.-2.4*g-3.63*u)+vec3(0,5.17-2.45*u,0);
    vec3 forward=normalize(vec3(0,2.67,0)-cam);
    vec3 right=normalize(cross(forward,vec3(0,1,0)));
    vec3 up=cross(right,forward);
    vec3 v=position-cam;
    float z=dot(v,forward);
    gl_Position=vec4(1.81*dot(v,right),-1.81*dot(v,up),1.004*z-.26,z);
    material=color;world=position;depth=z;
}
