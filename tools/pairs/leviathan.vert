#version 430
uniform vec2 size;
uniform float unfold,grow;
in vec3 param;
out vec3 local;
out vec3 st;
const float pi=3.14159265;
float phase;
float lift(float u){
    return .024*sin(6.6*u-.55)+.175*pow(u,3.)*sin(phase-5.8*u);
}
float radius(float u){
    return .178*pow(1.-u,.55)*(.92+.43*sin(4.6*u))*sqrt(1.-exp(-14.*u))+.025*u*u;
}
void main(){
    float u=param.x,a=param.y*2.*pi;
    float f=unfold;
    phase=.45*grow+4.4*f;
    float r=radius(u);
    vec3 p=vec3(1.74*u-.87,lift(u)+r*sin(a),.90*r*cos(a));
    if(param.z<.5){
        float snout=1.-smoothstep(.0,.24,u);
        p.y-=snout*r*.48*max(sin(a),0.);
        p.y+=(1.-smoothstep(.0,.09,abs(u-.67)))*pow(max(0.,sin(a)),74.)*.056;
        p.z+=.013*sin(11.*u+phase)*u;
    }else{
        float side=mod(param.z,2.)>.5?1.:-1.;
        float chord=pow(max(0.,sin(pi*u)),.61);
        if(param.z<2.5){
            float beat=sin(phase-.6+side*.6);
            float w=.060*chord+.04*(1.-u);
            p=vec3(-.318+(.36-.07*side)*u+.17*u*u+.028*sin(6.*u)+w*sin(a),
                  lift(.32)-.05-(.316+.081*side+.065*beat)*u+.067*u*u+w*sin(a)*.67,
                  side*(.105+u*(.29-.09*beat)+w*cos(a)*.38));
            p.y+=.0013*sin(73.*u)*chord;
        }else{
            float s=sin(phase-5.8);
            float w=.070*chord+.038*(1.-u);
            p=vec3(.864+.15*u*u-.04*chord+w*sin(a),
                   lift(1.)+(.21*side-.055*s)*u+.032*u*u+w*(.45*cos(a)-.18*sin(a)*cos(phase-5.8)),
                   side*.24*u);
        }
    }
    st=param;
    local=p;
    float phone=1.-step(1500.,size.x);
    float ang=mix( .065*(1.-grow),-.665-.615*phone,f);
    float h=(.053+.029*grow)*exp((2.61+.102*phone)*f);
    vec2 eye=vec2(-.87+1.74*.21,lift(.21)-.11*radius(.21));
    vec2 focus=mix(eye+vec2(-.023,.008)*(1.-grow),vec2(.072,-.04+.066*phone),pow(f,2.4));
    vec2 v=mat2(cos(ang),sin(ang),-sin(ang),cos(ang))*(p.xy-focus);
    gl_Position=vec4(v*vec2(2520.,-2520.)/(h*size),-p.z,1.);
}
