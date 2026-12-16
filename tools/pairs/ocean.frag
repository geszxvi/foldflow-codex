#version 430
// WATER
out vec4 color;
void main(){
    vec2 p=screen();
    float t=grow*.34+unfold;
    vec2 d=p-vec2(.24,1.15);
    float a=atan(d.x,-d.y);
    float shafts=fb(vec2(24.*a,t))+.33*fb(vec2(87.*a,t*.7));
    float surf=fb(vec2(p.x*11.+t,30./(1.43-p.y)));
    float dist=length(d*vec2(1.,.88));
    float beam=(.24+pow(shafts,3.)*1.1)*exp(-dist*1.87);
    vec3 rgb=vec3(.006,.032,.082)+vec3(.0,.24,.35)*pow(.51+.49*p.y,1.7)
            +vec3(.36,1.14,1.46)*beam+vec3(.95,1.5,1.5)*exp(-dist*5.7);
    rgb+=vec3(.7,1.,1.)*pow(surf,3.8)*smoothstep(.58,1.,p.y)*1.5;
    rgb+=vec3(.01,.08,.096)*fb(5.*p+t*.18);
    // Shoals at different depths.
    for(int k=0;k<3;k++){
        float z=float(k);
        vec2 q=(p-vec2(.49-.22*z,.39-.47*z)+vec2(.37*t-.3,.07*sin(3.*t+z)));
        q.y-=q.x*.44+.058*sin(6.*q.x+z);
        vec2 g=q*(11.+z*4.);vec2 i=floor(g);
        float rnd=hash(i+13.*z);
        vec2 b=fract(g)-.5+vec2(0.,.48*(rnd-.5));
        b.y+=b.x*(.10+.35*rnd);
        b/=vec2(1.+.27*sin(16.*t+rnd*17.),1.)*.175;
        float fish=1.-smoothstep(.85,1.1,length(b*vec2(1.,2.65)));
        fish=max(fish,step(.6,b.x)*step(b.x,1.39)*step(abs(b.y),.46*(b.x-.6)));
        rgb*=1.-.62*fish*step(.37,rnd)*(1.-smoothstep(.25,1.,length(q*vec2(1.74,5.))));
    }
    color=vec4(rgb+plankton(p),1.);
}
