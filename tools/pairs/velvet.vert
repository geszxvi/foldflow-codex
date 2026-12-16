out vec3 dye;
float rnd(inout uint x){
    x=x*747796405u+2891336453u;
    uint a=((x>>((x>>28u)+4u))^x)*277803737u;
    return float((a>>22u)^a)*2.3283064e-10;
}
void main(){
    uint seed=uint(gl_InstanceID)+92u;
    float u=rnd(seed),v=rnd(seed),s=rnd(seed),l=rnd(seed),k=rnd(seed),h=rnd(seed);
    vec2 p=2.12*vec2(u-.5,v-.5);
    vec4 c=cloth(p);
    float t=floor((float(gl_VertexID)+1.)*.5)*.5;
    float a=c.w+.32*(s-.5)+.22*t+.09*sin(177.*p.x+164.*p.y+grow*2.+unfold*4.);
    float len=(.011+l*.023)*t;
    vec2 tip=p+vec2(cos(a),sin(a))*len;
    gl_Position=vec4(tip*2520./size,.22-.51*t-.36*l,1.);
    dye=c.rgb*(.46+.47*t+.32*k+.28*h);
    dye+=vec3(.36,.28,.46)*pow(k,22.)*t*sqrt(c.r);
}
