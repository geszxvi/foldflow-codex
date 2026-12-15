#version 430
uniform float unfold;
const float grow=1.;
in vec3 point,normal;
in float back;
layout(location=0) out vec4 result;
const vec3 silver=vec3(.937,.97,1.);
const vec3 moon=vec3(.65,.777,1.);
const vec3 champagne=vec3(1.,.817,.642);
float sq(float a){return a*a;}
mat2 turn(float a){return mat2(cos(a),sin(a),-sin(a),cos(a));}
float band(float x,float w){return exp(-min(60.,sq(x/w)));}
float soft(float x,float w){return 1.-smoothstep(.59*w,1.08*w,abs(x));}
float ease(float x){x=clamp(x,0.,1.);return x*x*x*(10.+x*(-15.+6.*x));}
// Strip softboxes, a silk scrim and negative fill in the reflection dome.
vec3 studio(vec3 v,vec3 p,float f){
    vec3 n=normalize(v+.115*p);
    n.xy=turn(-.23+.085*grow+.28*f)*n.xy;
    float x=n.x,y=n.y,z=n.z;
    float d=y+.25*x-.13*z;
    float e=x-.39*y+.09*z;
    float b=x+.44*y+.18*z;
    
    vec3 c=vec3(.002,.003,.006);
    c+=silver*(.045*band(d-.57,.28)+.062*band(e+.62,.36));
    c+=silver*(1.46*soft(d-.71,.107)+.57*band(d-.69,.193)+1.4*band(d-.493,.014))*smoothstep(-.73,.19,-x+.24*z);
    c+=champagne*.57*band(d-.865,.051)*smoothstep(.09,.75,-x);
    c+=silver*(1.12*soft(e+.765,.102)+.52*band(e+.662,.194)+1.6*band(e+.54,.019))*smoothstep(-.64,.12,y-.2*z);
    c+=moon*.49*band(e+.475,.025)*smoothstep(-.25,.78,y);
    c+=silver*(1.65*soft(b-.76,.135)+.39*band(b-.57,.22)+1.3*band(b-.398,.018))*smoothstep(-.18,.66,-y+.52*z);
    c+=moon*(.31*band(b-.316,.04)+.063*band(b-.51,.32))*smoothstep(-.32,.42,-y);
    c+=silver*(1.78*soft(d+.823,.087)+.57*band(d+.77,.17)+.91*band(d+.56,.013))*smoothstep(.05,.46,x+.83*z);
    c+=champagne*.23*band(d+.64,.082)*smoothstep(.08,.51,x);
    c+=(silver*1.41*soft(.54*x+y-.16,.053)+moon*.51*band(.54*x+y-.27,.022)+silver*.7*band(e-.06,.011))*(1.-smoothstep(-.69,-.19,z));
    c+=moon*.39*band(z+.34,.034)*smoothstep(-.1,.69,-y);
    c+=silver*.68*band(z+.14,.105)*smoothstep(.14,.66,y);
    c*=mix(vec3(.86,.95,1.08),vec3(1.,.945,.883),smoothstep(.25,.91,y));
    return c;
}

void main(){
    vec3 no=normalize(normal);
    if(no.z<0.) no=-no;
    vec3 refl=reflect(vec3(0,0,-1),no);
    vec3 c=studio(refl,point,unfold);
    float rim=pow(clamp(1.-no.z,0.,1.),4.);
    c+=rim*mix(moon,champagne,smoothstep(-.2,.26,point.y))*.89;
    c*=smoothstep(.016,.33,dot(c,vec3(.29,.56,.15)));
    c*=1.-.86*smoothstep(.29,.98,point.y-.058-.008*unfold);
    c*=1.-back*.53*band(point.x,.26);
    c=vec3(1.)-exp(-c*1.05);
    c=pow(max(vec3(0.),c-.006),vec3(.70));
    float d=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5;
    result=vec4(clamp(c+d/255.,0.,1.),1.);
}