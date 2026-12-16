#version 430
uniform vec2 size;
uniform float unfold,grow;
out vec4 color;
const float pi=3.14159265;
const float tau=6.283185307;
// Optical coverage of a bundle of sub-pixel metal filaments, low-pass filtered.
float strand(float phase,float px){
    float c=cos(tau*phase);
    return .41+.51*c*(1.-smoothstep(.24,.62,px))+.09*(2.*c*c-1.)*(1.-smoothstep(.14,.28,px));
}
vec3 silk(vec2 p,float side,vec3 under){
    float g=grow,f=unfold;
    float t=.76*g+1.23*f;
    float angle=side*(.43+.23*g-.29*f)-.13;
    vec2 q=mat2(cos(angle),sin(angle),-sin(angle),cos(angle))*p;
    float x=q.x,y=q.y;
    float a=3.17*x+side*(1.07-1.42*t);
    float v=.21*sin(a)+.11*sin(1.63*a-.51*t)+side*(.42-.27*g+.22*f);
    float w=.26+.061*(1.-g)+.12*cos(a+side*.93)+f*(.17+.075*cos(4.2*x+t));
    float b=(y-v)/w;
    float across=clamp(b,-.99999,.99999);
    float u=asin(across)/pi;
    float z=cos(u*pi);
    float freq=side>0.?99.:78.;
    float base=freq*u+6.6*x+2.3*sin(3.*x-4.*u+.75*t);
    float delta=3.65*sin(1.96*x+2.23*u+side*t)+1.62*cos(7.*u-2.57*x+t)+4.65*u+1.45*t;
    float slit1=strand(base,fwidth(base));
    float slit2=strand(base+delta,fwidth(base+delta));
    float beat=.5+.5*cos(tau*delta);
    // Beat survives even where the camera no longer resolves a single wire.
    float texture1=.72*slit1+.47*slit2*(1.-slit1);
    float mask=1.-smoothstep(.995,1.005,abs(b));
    float band=sin(3.0*x-3.55*u+.54*side+2.*t);
    float reflection=pow(max(0.,band),8.);
    float edge=pow(1.-z,2.);
    float top=.5+.5*cos(6.6*u-2.02*x+side*t);
    vec3 blue=mix(vec3(.015,.085,.38),vec3(.09,.47,1.),top);
    vec3 metal=mix(blue,vec3(.88,.96,1.),smoothstep(-.6,.89,band));
    vec3 lit=metal*(.33+.63*top+.44*reflection)*(.47+.79*beat);
    lit+=vec3(.13,.41,.88)*edge;
    vec3 col=lit*(.21+1.02*texture1);
    col+=.31*vec3(.58,.8,1.)*reflection*slit2;
    col+=vec3(.37,.69,1.)*exp(-abs(1.-abs(b))*109.);
    return under*(1.-mask*(.46+.47*texture1))+col*mask;
}
void main(){
    vec2 p=(gl_FragCoord.xy-.5*size)/1260.;
    
    vec3 back=vec3(.006,.012,.046)+vec3(.015,.105,.27)*exp(-2.8*length(p+vec2(.51,.42)));
    vec3 rgb=silk(p,-1.,back);
    rgb=silk(p,1.,rgb);
    rgb*=1.-.4*smoothstep(.57,1.32,length(p));
    color=vec4(rgb,1.);
}
