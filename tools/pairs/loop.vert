#version 430
uniform vec2 size;
uniform float unfold;
out vec3 point, normal;
out float back;
mat2 turn(float a){return mat2(cos(a),sin(a),-sin(a),cos(a));}
const float PI=3.14159265359;
float f,tw,expansion,angle;
vec3 curve(float u){
    float angle2=2.*u+.22;
    return vec3(.638*cos(u)+.025*sin(2.*u),.029*sin(u)+.272*sin(angle2)-.008*cos(3.*u),-.225*sin(u)-.054*cos(angle2));
}
vec3 shape(float u,float v){
    // Invert the original analytic tube exactly for the shared pose.
    vec2 k=vec2(cos(u),sin(u)),h=turn(.79+1.31*f)*k;
    float s2=2.*h.x*h.y,c2=h.x*h.x-h.y*h.y,s3=s2*h.x+c2*h.y;
    float R=.269+.012*s3+.022*c2+.009*h.x;
    float a=.079+.023*h.y-.010*c2+.006*s3;
    float psi=.78*h.y+.5*c2+.29;
    vec2 b=turn(-psi)*(a*vec2(cos(v),sin(v))/vec2(.91,1.12));
    vec3 old=vec3(k*(R+b.x),.037*s2+.033*h.x+.010*s3+b.y);
    old*=vec3(1.+.82*expansion,1.+.55*expansion,1.+.43*expansion);
    old.yz=turn(-.65+.24*expansion)*old.yz;
    // The two arcs move in opposite depth planes and never weld together.
    vec3 t=normalize(curve(u+.005)-curve(u-.005));
    vec3 axis=normalize(vec3(0.,.225,.029+.544*cos(u)));
    vec3 outward=normalize(cross(t,axis)), binormal=cross(outward,t);
    float az=.79*sin(2.*u-.65)+.53*cos(u-.16)-.48;
    float w=.119+.028*cos(2.*u-1.6)+.012*sin(3.*u+.3);
    vec2 e=turn(az)*(w*vec2(1.13*cos(v-psi-az),.85*sin(v-psi-az)));
    vec3 finish=curve(u)+outward*e.x+binormal*e.y;
    vec3 p=mix(old,finish,tw);
    p.xy=turn(angle)*p.xy;
    return p;
}
void main(){
    f=unfold;
    expansion=1.-pow(1.-f,2.1);
    tw=smoothstep(.12,.94,f);
    angle=-1.07+.52*expansion+.075*sin(f*PI);
    // Four corners per quad, 896 samples around the loop.
    int id=gl_VertexID;
    float u=2.*PI*float((id/193)%896)/896.,v=2.*PI*float(id%193)/192.;
    vec3 p=shape(u,v);
    vec3 du=shape(u+.002,v)-shape(u-.002,v);
    vec3 dv=shape(u,v+.004)-shape(u,v-.004);
    normal=normalize(cross(du,dv));
    back=smoothstep(.04,.31,-p.z)*tw;
    point=p+vec3(0,0,.41*(1.-f));
    p.xy-=vec2(.012+.030*f,.058+.008*f);
    gl_Position=vec4(p.xy*vec2(2520.,-2520.)/size,-p.z,1.);
}