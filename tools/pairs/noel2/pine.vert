#version 430
uniform vec3 camera;
uniform float lens;
out vec3 pos,N,V;
flat out int kind;
out float tone;
out float depth;
#ifdef BALL
in vec3 direction,origin,radii;
in float material;
#elif defined(SPRIG)
in vec3 basis,root,tip;
in vec2 attr;
#else
in vec4 vertex;
#endif
void main(){
    tone=1.;
#ifdef BALL
    pos=origin+direction*radii;
    N=normalize(direction/radii);
    kind=int(material+.5);
    tone=fract(sin(dot(origin,vec3(3.43,9.102,46.19)))*917.57);
#elif defined(SPRIG)
    vec3 L=normalize(tip-root);
    vec3 B=normalize(cross(L,vec3(.11,1.,.017)));
    vec3 T=cross(B,L);
    float a=attr.y;
    vec2 h=mat2(cos(a),sin(a),-sin(a),cos(a))*basis.xy;
    vec3 delta=h.x*B+h.y*T;
    pos=mix(root,tip,basis.z)+attr.x*delta;
    N=normalize(delta+L*.23);
    kind=16;
    tone=.42+.65*abs(h.x)+.33*fract(attr.y);
#else
    pos=vertex.xyz;kind=int(vertex.w+.5);N=vec3(0.);
#endif
    vec3 forward=normalize(vec3(0,3.15,0)-camera);
    vec3 right=normalize(cross(forward,vec3(0,1,0)));
    vec3 up=cross(right,forward);
    V=camera-pos;
    float z=-dot(V,forward);
    depth=z;
    gl_Position=vec4(-lens*dot(V,right),lens*dot(V,up),1.004*z-.26,z);
}
