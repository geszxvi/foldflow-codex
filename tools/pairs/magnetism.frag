#version 430
// A ferrofluid droplet in a rising field. All length units are half-heights.
uniform vec2 size;
uniform float unfold,grow;
layout(location=0) out vec4 result;
float sq(float a){return a*a;}
mat2 turn(float a){return mat2(cos(a),sin(a),-sin(a),cos(a));}
float band(float x,float w){return exp(-min(60.,sq(x/w)));}
float soft(float x,float w){return 1.-smoothstep(.59*w,1.08*w,abs(x));}
float joinField(float a,float b,float w){
    float h=max(w-abs(a-b),0.)/w;
    return min(a,b)-.25*w*h*h;
}
float f,g,join,field,zoom,radius,approach;
mat2 roll,tilt,drift;
vec3 bead[6];
float br[6];
void prepare(){
    g=grow; f=unfold;
    join=smoothstep(.02,.38,f);
    field=smoothstep(.08,.98,f);
    zoom=smoothstep(.14,1.08,f);
    approach=smoothstep(.03,.45,f);
    radius=.173+.041*g+.18*join+3.85*zoom;
    roll=turn(-.48+.85*g-.16*f);
    tilt=turn(.08+.675*smoothstep(.06,.98,f));
    drift=turn(.06-.26*f);
    for(int j=0;j<6;j++){
        float i=float(j);
        float y=cos(i*1.047+.13);
        float x=sin(i*1.047+.13);
        float contact=smoothstep(.006+.021*i,.79+.034*i,g);
        float late=smoothstep(.014*i,.30+.017*i,f);
        vec2 p=mix(vec2(x*.334,y*.544),vec2(x,y)*(.224+.021*sin(4.*i)),contact);
        p=turn((.11+.18*sin(2.4*i))*(1.-contact)+.38*contact-.60*late)*p;
        p.x*=.96+.04*contact;
        p=turn(-.21*(1.-g))*p;
        p*=1.-late;
        bead[j]=vec3(p,(.119*cos(4.1*i)+.045)*(1.-late));
        br[j]=(.083+.030*cos(i*2.08)+.012*sin(i*3.1))*(1.+.27*contact)*(1.-.6*late);
    }
}
// Standing waves at 120 degrees share their crests. The saturated hexagonal
// mode steepens as the field builds, with smooth tips and a curved meniscus.
float normalField(vec3 p){
    vec2 uv=drift*p.xy;
    uv+=vec2(.064*sin(2.8*uv.y+1.55*f+.84*uv.x),.048*sin(3.2*uv.x-2.*f));
    uv+=vec2(.128,-.18)*(1.-f)+vec2(.054,.034);
    vec2 k=uv*mix(23.,13.7,field);
    float h=(cos(k.x)+2.*cos(.5*k.x)*cos(.8660254*k.y))/3.;
    float t=.5+.5*h;
    float peak=sq(sq(t))*t;
    float bias=.90+.15*cos(3.25*uv.x-3.1*uv.y+2.5*f)+.09*sin(4.6*uv.y+2.2*uv.x);
    float strength=mix(.043,.248,field)*approach;
    return strength*bias*(.90*peak+.31*h-.144);
}
float map(vec3 p){
    vec3 q=p;
    q.xy=roll*q.xy;
    q.yz=tilt*q.yz;
    float d=length(q+vec3(0,0,radius-.215)) - radius;
    if(f<.41){
        for(int i=0;i<6;i++)d=joinField(d,length(p-bead[i])-br[i],.078+.045*g);
    }
    if(f>.03){
        float lat=1.-smoothstep(.37,.84,abs(q.z-.215));
        d-=normalField(q)*lat;
    }
    return d;
}
vec3 normalAt(vec3 p){
    vec2 e=vec2(.00032,0);
    return normalize(vec3(map(p+e.xyy)-map(p-e.xyy),map(p+e.yxy)-map(p-e.yxy),map(p+e.yyx)-map(p-e.yyx)));
}
vec3 lights(vec3 r,vec3 p){
    vec3 c=vec3(.001,.002,.006);
    vec3 steel=vec3(.61,.77,1.);
    vec3 pearl=vec3(.93,.975,1.);
    vec3 iris=vec3(.063,.175,.84);
    vec3 gold=vec3(1.,.51,.19);
    vec3 a=normalize(r+.16*p);
    a.xy=turn(.23-.35*g+.50*f)*a.xy;
    float x=a.x,y=a.y,z=a.z;
    float l=y-.25*x-.12*z;
    float w=x+.44*y-.17*z;
    float b=x-.25*y+.05*z;
    float v=smoothstep(-.4,.51,z-.42*x);
    c+=pearl*(1.9*soft(l-.687,.154)+.82*band(l-.57,.253)+.52*band(l-.325,.02))*v;
    c+=steel*(2.1*soft(b+.81,.087)+.49*band(b+.81,.285))*smoothstep(-.55,.25,y+.46*z);
    c+=pearl*1.7*band(w+.95,.021);
    c+=iris*.92*band(b+.60,.084)*smoothstep(-.68,.37,y);
    c+=steel*.47*band(y+.64,.11)*smoothstep(-.7,.1,-z);
    c+=iris*.68*band(l+.78,.095);
    c+=pearl*(2.4*soft(l+.887,.049)+.35*band(l+.84,.14))*smoothstep(-.09,.52,-x+.32*z);
    c+=gold*(1.66*soft(b-.87,.048)+.49*band(b-.86,.135))*smoothstep(-.69,.55,y);
    c+=pearl*1.87*band(b-.77,.022)*smoothstep(-.55,.48,y);
    c+=steel*1.38*band(w-.63,.046)*smoothstep(.12,.58,-y);
    c+=vec3(.78,.89,1.)*.29*band(z+.73,.14);
    return c;
}
vec3 render(vec2 uv){
    uv+=vec2(.0,.072);
    if(f<.025 && length(uv)>mix(.87,.64,g))return vec3(0.);
    vec3 p=vec3(uv,2.85);
    bool hit=false;
    for(int i=0;i<320;i++){
        float d=map(p);
        if(d<.000075){hit=true;break;}
        p.z-=max(d*mix(.77,.30,approach),d-.61);
        if(p.z< -4.5)break;
    }
    if(!hit)return vec3(0);
    vec3 n=normalAt(p);
    vec3 v=reflect(vec3(0,0,-1),n);
    vec3 c=lights(v,p);
    float ao=clamp(.27+.6*map(p+n*.125)/.125+.23*map(p+n*.038)/.038,.1,1.);
    float vis=clamp(.3+map(p+v*.148)/.14,.12,1.);
    c*=.48+.52*smoothstep(.04,.97,dot(c,vec3(.25,.65,.1)));
    c*=1.-field*(.32+.25*sin(2.8*uv.x+1.91*uv.y+.7));
    float rim=pow(1.-clamp(n.z,0.,1.),4.);
    c=c*ao*mix(.45,1.,vis)+ao*rim*vec3(.28,.44,.73);
    c*=1.-.85*smoothstep(.31,.98,uv.y);
    return c;
}
void main(){
    prepare();
    vec2 coord=gl_FragCoord.xy-.5*size;
    vec3 col=vec3(0);
    vec2 e=vec2(.125,.375);
    for(int i=0;i<4;i++){
        col+=render((coord+e)*vec2(1.,-1.)/1260.);
        e=vec2(e.y,-e.x);
    }
    vec3 c=1.-exp(-.30*col);
    c=pow(max(vec3(0),c-.004),vec3(.65));
    float d=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5;
    result=vec4(clamp(c+d/255.,0.,1.),1);
}