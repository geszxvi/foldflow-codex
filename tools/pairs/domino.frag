#version 430
in vec3 local,world;
flat in vec3 tile;
out vec4 result;
float band(float x,float w){return exp(-abs(x)/w);}
void main(){
    vec3 n=normalize(cross(dFdx(world),dFdy(world)));
    if(n.z<0.)n=-n;
    vec3 v=normalize(vec3(-world.xy,4.16-world.z));
    float z=local.z;
    float goldSide=1.-smoothstep(.20,.247,z);
    float bevel=smoothstep(.193,.24,z)*(1.-smoothstep(.24,.263,z));
    n=normalize(n+vec3(.039*local.x,.028*local.y,0.)*(1.-goldSide));
    vec3 r=normalize(reflect(-v,n)+.35*world);
    float a=r.x-.46*r.y+.11*r.z;
    float b=r.y+.48*r.x-.37*r.z;
    float c=r.x+.24*r.y-.28*r.z;
    vec3 warm=vec3(1.,.51,.115), pale=vec3(1.,.832,.52);
    vec3 steel=vec3(.67,.768,.92);
    vec3 col=vec3(.014,.019,.027)+steel*.035*(.5+.5*n.y);
    col+=steel*(.32*band(a+.35,.155)+.105*band(b+.54,.31)+.17*band(c-.74,.25));
    col+=vec3(.95,.86,.72)*.11*band(c+.01,.16);
    col*=.81+.22*tile.z;
    float spec=1.6*band(c+.47,.17)+2.5*band(b-.37,.21)+2.6*band(a-.81,.132)+.7*band(c-.1,.28);
    float line=band(z+.195,.027);
    vec3 edge=warm*(.62+spec)+pale*(.67*line+2.15*band(a+.6,.061)+1.55*band(b-.72,.082));
    edge*=.23+.82*smoothstep(-.39,.18,z);
    col=mix(col,edge,goldSide);
    col+=bevel*pale*(.21+1.53*spec);
    float occlude=smoothstep(.001,.117,tile.x)*(.75-.25*local.x);
    col*=1.-.79*occlude;
    col*=.28+.72*smoothstep(-.21,.26,world.z+.28*world.y+.13*world.x);
    col*=1.-.92*smoothstep(.31,1.,world.y);
    float d=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5;
    result=vec4(clamp(pow(1.-exp(-1.14*col),vec3(.60))+d/255.,0.,1.),1.);
}