#version 430
// Resonance: orthographic metal sculpture and a displaced reflecting pool.
// Screen space is in half-heights. A shared world unit spans 1260 pixels.
uniform vec2 size;
uniform float unfold, grow;
layout(location=0) out vec4 result;
const vec3 silver=vec3(.937,.97,1.);
const vec3 moon=vec3(.65,.777,1.);
const vec3 champagne=vec3(1.,.817,.642);
float sq(float a){return a*a;}
mat2 turn(float a){return mat2(cos(a),sin(a),-sin(a),cos(a));}
float band(float x,float w){return exp(-min(60.,sq(x/w)));}
float soft(float x,float w){return 1.-smoothstep(.59*w,1.08*w,abs(x));}
float ease(float x){x=clamp(x,0.,1.);return x*x*x*(10.+x*(-15.+6.*x));}
float joinField(float a,float b,float w){
    float h=max(w-abs(a-b),0.)/w;
    return min(a,b)-.25*w*h*h;
}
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
float release,phase,scaleR,level,spread;
mat2 pitch,roll;
float ring(vec3 p){
    p.z-=level;
    p.xy=roll*p.xy;
    p.yz=pitch*p.yz;
    p/=scaleR;
    float l=length(p.xy);
    vec2 k=p.xy/max(.000001,l);
    vec2 h=turn(phase)*k;
    float s2=2.*h.x*h.y, c2=h.x*h.x-h.y*h.y;
    float s3=(s2*h.x+c2*h.y);
    float r=.269+.012*s3+.022*c2+.009*h.x;
    float crossR=.079+.023*h.y-.010*c2+.006*s3;
    vec2 v=vec2(l-r,p.z-.037*s2-.033*h.x-.010*s3);
    v=turn(.78*h.y+.5*c2+.29)*v;
    v*=vec2(.91,1.12);
    return (length(v)-crossR)*scaleR;
}
// A dispersing radial pulse, its returning crest and two oblique currents.
float heightAt(vec2 xy){
    vec2 p=xy;
    float f=unfold;
    float wet=smoothstep(.04,.40,f);
    float warp=ease((f-.09)/.79);
    p.xy=turn(.32*warp)*p.xy;
    p+=warp*vec2(.125*sin(3.43*p.y+1.12*p.x-.9*f)+.042*sin(4.1*p.x-2.83*p.y+.4),
                  .12*cos(3.29*p.x-.81*p.y+.22*f)+.035*cos(4.15*p.y+1.83*p.x));
    p-=vec2(.147,-.008)*warp;
    p.y*=1.+.21*warp;
    float r=sqrt(dot(p,p)+.0036);
    float front=1.-smoothstep(.035,.48,r-(.205+1.86*f));
    float v=.021*sin(14.1*r-13.25*f+.28)+.0035*sin(23.3*r-18.5*f-1.6);
    v+=.020*cos(9.2*r-10.2*f+.21*warp*sin(p.x*4.2));
    v+=warp*(.022*sin(7.*p.x-3.7*p.y+2.35*sin(2.4*p.y)-6.*f)+.011*cos(8.7*p.y+5.33*p.x+4.4*f));
    float ripple=.036*band(r-.259-1.48*f,.097)-.017*band(r-.194-1.3*f,.092);
    return front*wet*(v*(.8+.28*warp)+ripple);
}
vec3 poolNormal(vec2 p){
    vec2 e=vec2(.00045,0);
    return vec3(heightAt(p-e)-heightAt(p+e),heightAt(p-e.yx)-heightAt(p+e.yx),.00090);
}
vec3 ringNormal(vec3 p){
    vec2 e=vec2(.00022,0.);
    return vec3(ring(p+e.xyy)-ring(p-e.xyy),ring(p+e.yxy)-ring(p-e.yxy),ring(p+e.yyx)-ring(p-e.yyx));
}
vec3 samplePoint(vec2 uv){
    vec2 xy=uv+vec2(.012*(1.-release),.058-.025*release);
    float r=length(xy), f=unfold;
    if(f<.04 && r>.51*scaleR)return vec3(0);
    float surface=heightAt(xy);
    vec3 p=vec3(xy,surface);
    bool hit=false;
    float blend=.033+.029*release;
    float ringPart=0.;
    if(r<.535*scaleR && f<.67){
        p.z=level+.55*scaleR;
        for(int i=0;i<88;i++){
            float a=ring(p);
            float b=p.z-surface;
            float d=joinField(a,b,blend);
            if(d<.000055){
                ringPart=clamp(.5+.5*(b-a)/blend,0.,1.);
                hit=true;
                break;
            }
            if(a>blend && b<.0002)break;
            p.z-=max(.000045,d*.68);
        }
        if(!hit)p.z=surface;
    }
    float gate=smoothstep(.035,.23,f)*(1.-smoothstep(.02,.52,r-.19-2.12*f));
    if(ringPart<=0. && gate<=0.)return vec3(0);
    vec3 no=vec3(0,0,1);
    if(ringPart<1.)no=poolNormal(xy)/.00090;
    if(ringPart>0.)no=mix(no,ringNormal(p)/.00044,ringPart);
    no=normalize(no);
    vec3 refl=reflect(vec3(0,0,-1),no);
    vec3 radiance=studio(refl,p,f);
    float rim=pow(clamp(1.-no.z,0.,1.),4.);
    radiance+=ringPart*rim*mix(moon,champagne,smoothstep(-.2,.26,xy.y))*.89;
    float area=mix(gate,1.,smoothstep(0.,.78,ringPart));
    float headroom=1.-.86*smoothstep(.29,.98,uv.y);
    float focus=mix(.255,.08,ringPart);
    radiance*=smoothstep(.016,focus+.25,dot(radiance,vec3(.29,.56,.15)));
    return radiance*area*headroom;
}
void main(){
    spread=ease(unfold/.64);
    release=ease(unfold/.47);
    level=mix(.41,-.365,ease((unfold-.023)/.615));
    phase=-1.24+2.03*grow+.88*release;
    roll=turn(1.41-.34*grow-.88*release);
    pitch=turn(1.10-.45*grow-.63*release);
    scaleR=.338+.662*grow+.45*spread;
    vec2 xy=(gl_FragCoord.xy-.5*size)*vec2(1.,-1.)/1260.;
    vec3 sum=vec3(0);
    for(int j=0;j<4;j++){
        vec2 o=vec2(.125,.375);
        if(j==1)o=vec2(.375,-.125);
        if(j==2)o=vec2(-.125,-.375);
        if(j==3)o=vec2(-.375,.125);
        sum+=samplePoint(xy+o/1260.);
    }
    vec3 c=sum*.25;
    c=vec3(1.)-exp(-c*1.05);
    c=pow(max(vec3(0.),c-.006),vec3(.70));
    float d=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5;
    result=vec4(clamp(c+d/255.,0.,1.),1.);
}
