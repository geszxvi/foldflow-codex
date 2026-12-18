#version 430
in vec3 world,material;
in float depth;
out vec4 fragColor;
uniform float u;
void main(){
    vec3 normal=normalize(cross(dFdx(world),dFdy(world)));
    float tilt=abs(dot(normal,normalize(vec3(.4,.8,-.52))));
    float w=length(world.xz);
    float h=world.y;
    vec3 light=vec3(.11,.18,.38)+vec3(.36,.44,.49)*pow(tilt,3.);
    vec3 warmth=vec3(1.,.51,.167);
    light+=warmth*.49*exp(-abs(w-1.4)*1.5)*(1.-smoothstep(0.,3.6,h));
    light+=warmth*exp(-abs(w-.79)*2.)*.54;
    light+=warmth*exp(-length(vec2(abs(world.x)-2.5,mod(world.z+.175,2.35)-1.175))*1.12)*.97;
    if(h<.001){
        light*=.42+.5*smoothstep(.72,2.24,w);
        light*=.72+.28*smoothstep(-2.,.75,world.z);
        light+=warmth*.21*exp(-abs(world.z+1.6)*1.62);
        light*=.77+.22*exp(-abs(abs(world.x)-.64)*5.);
    }
    vec3 c=material*light;
    if(material.r>2.)c=material*(.74+.26*cos(world.y*15.+u*8.+world.x*4.));
    float haze=smoothstep(12.,38.,depth);
    c=mix(c,vec3(.086,.186,.33),haze);
    fragColor=vec4(c,1);
}
