#version 430
uniform vec2 size;
uniform float grow,unfold;
in vec3 pos;
out vec3 local,world;
flat out vec3 tile;
mat2 turn(float a){return mat2(cos(a),sin(a),-sin(a),cos(a));}
float bell(float x){return exp(-x*x);}
vec3 motion(vec2 q){
    float g=grow,f=unfold;
    float wave=q.y-.41*q.x+.15*sin(3.2*q.x+1.6*g);
    float ridge=bell(3.42*(wave+1.35-1.6*g-.96*f));
    float echo=bell(4.6*(wave+2.10-1.60*g-1.08*f));
    float b=sin(5.1*q.x+2.64*q.y+3.45*g+4.4*f+.67*sin(5.3*q.y-2.27*f));
    float flank=bell(3.4*(q.y+.73*q.x-.21*cos(q.x*4.85)-1.75+1.9*f));
    float rise=.048+.19*ridge+.088*echo+.15*flank+.06*b;
    float swing=.06+.98*ridge+.63*echo+.97*flank+.34*b;
    return vec3(rise,swing,.055+.20*sin(5.55*wave-3.1*g+4.2*f));
}
void main(){
    int k=gl_InstanceID;
    float i=float(k%33)-16.,j=float(k/33)-10.;
    vec2 grid=vec2(i,j);
    vec2 stepSize=vec2(.107,.223);
    vec2 xy=stepSize*grid;
    vec3 h=motion(xy);
    float shade=motion(xy-vec2(stepSize.x,0)).x-h.x;
    vec3 d=pos*.0497;
    d.xz=turn(h.y)*d.xz;
    d.yz=turn(h.z)*d.yz;
    vec3 p=vec3(xy,h.x)+d;
    p.xz=turn(.39-.16*grow+.16*unfold)*p.xz;
    p.yz=turn(-.38+.10*grow-.16*unfold)*p.yz;
    p.xy=turn(-.57+.085*grow-.15*unfold)*p.xy;
    world=p;local=pos;tile=vec3(shade,h.y,fract(34.637*sin(float(k)*10.837)));
    gl_Position=vec4(p.xy*vec2(2520.,-2520.)/size,-p.z*.51,1.-.24*p.z);
}