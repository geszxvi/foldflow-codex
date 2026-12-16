#version 430
uniform vec2 size;
uniform float grow,unfold;
out vec3 silver;
float rand(inout uint x){
    x=x*747796405u+2891336453u;
    uint a=((x>>((x>>28u)+4u))^x)*277803737u;
    return float((a>>22u)^a)*2.3283064e-10;
}
const float tau=6.283185307;
void main(){
    uint seed=uint(gl_VertexID)+927u;
    float a=rand(seed)*tau,b=rand(seed)*tau,k=rand(seed),v=rand(seed);
    float h=rand(seed),s=rand(seed),j=rand(seed),t=rand(seed);
    float f=unfold;
    float wave=sin(3.14159265*f);
    float g=mix(grow,smoothstep(.22*k,.8+.2*k,grow),.48);
    float phase=3.*a;
    // Ridges of a sixfold standing mode split into twelve during the frequency sweep.
    float mode=cos(phase*2.);
    float x=cos(b);
    float w=sin(b);
    float inner=.5+.5*mode;
    float r0=.572+.188*mode+(.107+.076*inner)*x;
    float r1=.63+.127*mode+.048*cos(12.*a)+(.136+.064*mode)*x;
    float lift=.15*w;
    if(v<.29){
        r0=.357-.133*mode+.081*x;
        r1=.414-.112*mode+.069*cos(12.*a)+.107*x;
        lift=-.052+.118*w;
    }else if(v<.46){
        r0=.949+.027*mode+.006*x;
        r1=.872-.094*cos(12.*a)+.047*x;
        lift=.07*w-.115;
    }else if(v<.56){
        r0=.197+.058*mode+.022*x;
        r1=.196+.082*cos(12.*a)+.03*x;
        lift=.08*w;
    }
    // Narrow streams trace the two edges of each antinode.
    if(v>.56 && v<.73){
        float band=floor(k*4.);
        float m=band<2.?-1.:1.;
        r0=.572+.188*mode+(.107+.076*inner)*m+(.028+.017*mod(band,2.))*m;
        r1=.63+.127*mode+.048*cos(12.*a)+(.136+.064*mode)*m+(.028+.017*mod(band,2.))*m;
        lift=.015*w;
    }
    float r=mix(r0,r1,f)+wave*(.091*cos(9.*a+2.*b)+.055*w);
    float depth=lift+.055*sin(6.*a+2.*f)+.097*f*cos(6.*a+b)+.24*wave*(k-.5);
    float grain=(h+s+j-1.5)*(.009+.068*pow(t,4.));
    float jump=sin(3.141593*g);
    float radius=mix(.96*sqrt(k),r+grain,g)+.046*jump*sin(6.*a+18.*k+6.*g);
    float theta=a+(.24*(g-1.)+.48*f)+wave*(.13*w+.1*sin(6.*a+8.*f))+.014*f*w;
    float z=g*depth+(jump+.52*wave)*.25*(s-.5);
    vec2 p=radius*vec2(cos(theta),sin(theta));
    p.y=p.y*(1.-.09*f)-.25*f*z;
    p/=1.-.35*z;
    float phone=1.-step(1500.,size.x);
    float scale=mix(.387,.82-.31*phone,f);
    p*=scale;
    p.y*=1.+.22*phone*f;
    p.y+=.045*f;
    p*=1.+.45*(1.-g);
    p.y*=1.+.65*(1.-g);
    float coarse=rand(seed);
    float sizePx=2.06+1.34*pow(coarse,6.)+f*.5;
    gl_PointSize=sizePx;
    gl_Position=vec4(p*2520./size,0.,1.);
    float glint=pow(rand(seed),14.);
    float key=.5+(.21+.29*g)*sin(2.*theta+.95+2.7*depth+1.1*f);
    float sparkle=pow(.5+.5*cos(b+3.*theta+f*6.),4.);
    vec3 tint=mix(vec3(.55,.74,1.),vec3(1.,.945,.84),smoothstep(.05,.87,key));
    float density=(.83-.44*g+.67*f)*(.56+.55*key+.65*sparkle)*(.66+.35*w);
    silver=tint*density*pow(1.-.7/sizePx,2.)*(.28+1.4*pow(coarse,3.)+3.3*glint)*(.92+z);
    silver*=mix(1.-smoothstep(.42,1.,k),1.,g);
    if(v>.965){
        // Isolated highlights and grains that stay outside the main ridges.
        p=vec2(cos(a+f),sin(a+f))*(.2+1.42*k+.075*sin(b+grow*3.+f*4.))*scale;
        gl_Position.xy=p*2520./size;
        gl_PointSize=1.7+glint*3.1;
        silver=tint*(.12+glint*1.26);
    }
}
