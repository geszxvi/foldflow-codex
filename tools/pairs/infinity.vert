#version 430
uniform vec2 size;
uniform float grow,unfold;
in vec4 vert;
out vec3 world,local;
flat out vec4 paint;
mat2 rot(float a){return mat2(cos(a),sin(a),-sin(a),cos(a));}
void main(){
    float g=grow,f=unfold;
    float id=float(gl_InstanceID);
    float zoom=1.-pow(1.-f,1.65);
    float travel=10.4*zoom;
    float i=id-travel;
    float phase=.076*id+.50*(1.-g);
    float radius=.307*exp(-.158*id)*(1.-.38*(1.-g));
    float near=exp(-.124*i)*.486;
    float width=mix(radius,near,zoom);
    float angle=.48+.68*g+.134*id+.32*sin(.20*id+2.7*g)+1.3*f+zoom*(.038*id+.14*sin(.48*i-.7));
    vec3 q=vert.xyz;
    q.xy=rot(angle)*q.xy;
    q.yz=rot((1.-zoom)*(.14+.24*sin(.304*id+3.1*g))+.085*zoom*cos(.23*i))*q.yz;
    q.xz=rot(.14*cos(phase*3.+4.*g+2.*f))*q.xz;
    vec2 shift=vec2(.097*sin(.318*i+.54),.076*cos(.31*i+.89))*zoom;
    q*=width;
    q.xy+=shift-.06*vec2(0,1);
    q.z=vert.z*min(.31,width)+.15-.045*id;
    local=vert.xyz;
    world=q;
    paint=vec4(vert.w,fract(.35*id),1.,.28*g+.68*f+.04*id);
    gl_Position=vec4(q.xy*vec2(2520.,-2520.)/size,-q.z*.29,1.);
}