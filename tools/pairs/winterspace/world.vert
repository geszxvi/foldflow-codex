#version 430
uniform vec3 camera;
uniform float lens,train;uniform vec3 aim;uniform vec2 size;
out vec3 pos,N,V;
flat out int kind;
out float tone;
out float depth;
#ifdef GROVE
in vec4 root4,vertex;
#elif defined(BALL)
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
#ifdef GROVE
    float a=root4.x+root4.z;
    vec2 p=mat2(cos(a),sin(a),-sin(a),cos(a))*vertex.xz;
    pos=root4.xyz+vec3(p.x,vertex.y,p.y)*root4.w;
    N=vec3(0);kind=int(vertex.w+.5);
    tone=.44+.34*fract(17.27*a);
#elif defined(BALL)
    pos=origin+direction*radii;
    N=normalize(direction/radii);
    kind=int(material+.5);
    if(kind==0){
      float g=sin(317.*pos.x+514.*pos.y+303.*pos.z)*cos(pos.y*121.);
      pos+=direction*radii*.182*g; N=normalize(N+vec3(g*.37,g*.26,-.1*g));
    }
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
    if(kind==28){
        float ctr=pos.x<1.88?1.24:pos.x<3.19?2.48:pos.x<5.13?4.21:pos.x<6.94?6.01:pos.x<8.57?7.8:9.37;
        float a=-train/.679;
        vec2 hub=vec2(ctr,.831);
        pos.xy=hub+mat2(cos(a),sin(a),-sin(a),cos(a))*(pos.xy-hub);
        kind=21;
    }
    pos.x+=train;
    vec3 forward=normalize(aim-camera);
    vec3 right=normalize(cross(forward,vec3(0,1,0)));
    vec3 up=cross(right,forward);
    V=camera-pos;
    float z=-dot(V,forward);
    depth=z;
    gl_Position=vec4(-lens*dot(V,right),lens*dot(V,up),1.00024*z-.117,z);
    gl_Position.xy*=vec2(2504.,2504.)/size;
}

