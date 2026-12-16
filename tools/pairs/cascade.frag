#version 430
in vec3 world,material,normal;
uniform float grow,unfold;
out vec4 result;
float band(float x,float w){return exp(-abs(x)/w);}
float strip(float x,float w){return 1.-smoothstep(.42*w,w,abs(x));}
void main(){
    vec3 n=normalize(normal);
    vec3 geom=normalize(cross(dFdx(world),dFdy(world)));
    if(geom.z<0.)geom=-geom;
    float u=material.x,z=material.y;
    float rim=smoothstep(.22,.432,abs(u));
    n=normalize(mix(n,geom,mix(.32,1.,rim)));
    vec3 v=normalize(vec3(-world.xy-vec2(.27,-.32),3.45-world.z));
    vec3 r=normalize(reflect(-v,n)+.31*world);
    vec3 blue=vec3(.018,.138,.93), ice=vec3(.43,.75,1.),chrome=vec3(.91,.97,1.);
    float a=r.x-.32*r.z+.21*r.y;
    float b=r.y+.48*r.x-.19*r.z;
    float c=r.x-.58*r.y+.31*r.z;
    vec3 col=vec3(.006,.013,.044)+vec3(.046,.109,.203)*max(0.,r.y+.15);
    col+=blue*(1.55*band(a-.52,.158)+1.2*band(b+.53,.13)+.58*band(c+.91,.25));
    col+=ice*(1.3*band(a+.64,.092)+.85*band(b-.66,.19)+.76*band(c-.96,.073));
    col+=chrome*(1.18*strip(a+.66,.069)+1.28*band(b-.63,.085)+1.9*band(c+.4,.047));
    float face=smoothstep(-.54,.01,z);
    col*=.24+.76*face;
    float line=band(u+.327,.031);
    col*=.73-.41*smoothstep(.04,.44,u);
    col+=ice*(.5+.72*max(0.,n.y))*line;
    col+=blue*.41*band(u-.409,.02);
    col+=chrome*1.25*band(u+.39,.013)*(.32+.68*abs(n.y));
    col*=smoothstep(-.52,-.26,z)*(.35+.65*smoothstep(-.35,.2,world.z));
    col*=mix(1.,.13+.87*smoothstep(-.72,.025,world.z),unfold);
    col*=1.-.925*smoothstep(.29,.98,world.y);
    col*=1.-.22*smoothstep(.78,1.3,length(world.xy));
    result=vec4(pow(1.-exp(-col*1.09),vec3(.59)),1.);
}