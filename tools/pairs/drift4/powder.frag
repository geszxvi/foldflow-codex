#version 430
uniform sampler2D noiseTex;
in vec4 value;
in vec2 seed;
in float kind;
in float blurline;
out vec4 color;
void main(){
    vec2 p=gl_PointCoord*2.-1.;
    p.y+=blurline*p.x;
    float r=dot(p,p);
    if(r>1.)discard;
    float alpha=1.-smoothstep(.23,1.,r);
    if(kind==1.){
        vec2 st=p*.009+seed;
        float n=texture(noiseTex,st).r*.45+texture(noiseTex,st*2.15).r*.27+texture(noiseTex,st*5.1).r*.16+texture(noiseTex,st*14.1).r*.12;
        alpha=clamp((1.-r)*1.6+1.9*(n-.7),0.,1.)*(1.-r);
    }
    color=vec4(value.rgb,alpha*value.a);
}
