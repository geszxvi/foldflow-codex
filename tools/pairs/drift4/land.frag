#version 430
uniform vec3 cam;
uniform int lightPass;
uniform sampler2D noiseTex;
uniform sampler2D roadgrain;
in vec3 world,norm;
in vec2 attr;
out vec4 color;
float noiseAt(vec2 p){return textureLod(noiseTex,p/512.,0.).x;}
float ridges(vec2 uv){
    float acc=.0,w=.55;
    for(int i=0;i<6;i++){
        acc+=w*abs(noiseAt(uv)-.48)*2.;
        w*=.54;
        uv=mat2(1.75,1.13,-1.13,1.75)*uv;
    }
    return acc;
}
void main(){
    if(world.z<0.)discard;
    if(lightPass!=0){color=vec4(1.);return;}
    vec3 n=normalize(norm);
    vec3 skyLight=vec3(.59,.705,.852);
    vec3 rel=world-cam;
    float depth=length(rel);
    vec3 view=normalize(rel);
    vec3 sun=normalize(vec3(-.413,-.91,.297));
    float glow=length(view-sun);
    float facing=dot(sun,n);
    float d=attr.y;
    vec3 c;
    if(attr.x>2.5 && attr.x<3.5){
        c=(world.z<1.38 && world.z>1.02) || world.z>1.526 ? vec3(.805,.194,.04):vec3(.764,.745,.692);
        c*=.53+.42*max(.0,dot(n,sun))+.12*abs(n.y);
    }else if(attr.x>3.5 && attr.x<4.5){
        vec2 st=(world.xy+vec2(.42,.84)*world.z)*14.;
        float frost=noiseAt(st)*.62+noiseAt(st*2.7)*.38;
        if(d>-.1 && frost<.344)discard;
        float dust=smoothstep(.21,.91,d+.67*(frost-.52)+.114*n.z);
        vec3 pine=vec3(.033,.073,.105)+max(0.,d)*.114;
        c=mix(pine,skyLight*(.66+.23*abs(n.z)),dust);
        c+=vec3(.87,.41,.109)*max(0.,facing)*dust*smoothstep(1.,11.,world.z);
        c*=(.76+.30*smoothstep(.15,5.6,world.z))*(.63+.8*frost);
        c+=vec3(.3,.16,.046)*smoothstep(.2,.82,facing)*smoothstep(2.4,8.,world.z)*(.25+.75*dust);
        c+=vec3(.173,.084,.027)*exp(-glow*4.);
    }else if(abs(attr.x-2.)<.1){
        float grain=noiseAt(world.xy*11.7)*.07+noiseAt(world.xy*1.72)*.08+.33*(texture(roadgrain,world.xy*.11).x-.56);
        c=skyLight*(.74+.22*n.z+grain)+vec3(.43,.23,.095)*max(.0,facing)*d;
        c=mix(vec3(.69,.77,.87),c,smoothstep(.0,.32,world.z));
    }else{
        bool near=attr.x>2.;
        vec2 st=(world.xy+world.z*vec2(.24,-.35))*(near?.9:.147);
        float relief=ridges(st);
        float rock=noiseAt(st*vec2(4.,1.4))*.2+noiseAt(st*vec2(11.,6.))*.14;
        vec3 b=normalize(n+vec3(dFdx(relief),dFdy(relief),.0)*.71);
        float lit=clamp(dot(b,sun),0.,1.)*d;
        float strata=sin(world.z*.68+st.y*.69+relief*5.);
        float cap=smoothstep(.49,.69,n.z+.60*(relief-.41)+1.4*(rock-.17)+.075*strata);
        vec3 granite=vec3(.113,.135,.18)*(.19+rock*2.7+relief*.87);
        c=mix(granite,skyLight*(.71+.28*n.z),cap);
        c*=.72+.17*relief+.36*n.z;
        c+=vec3(1.,.51,.22)*(cap*.31+.34)*pow(lit,.89);
        c+=vec3(.17,.057,-.014)*smoothstep(66.,227.,world.z);
        c*=.74+rock*.88+relief*.29;
        if(near){
            vec2 wall=vec2(dot(world.xy,vec2(.55,.84))+world.z*.43,world.z);
            float cracks=ridges(wall*vec2(4.5,2.1));
            float grit=noiseAt(wall*37.);
            float flake=smoothstep(.35,.8,n.z+.69*(cracks-.47));
            c*=mix(.48+.19*grit+.64*cracks,1.,flake);
            c+=vec3(.11,.13,.16)*flake;
        }
    }
    vec3 fog=vec3(.623,.706,.815)+vec3(.32,.102,-.043)*exp(-glow*2.);
    float density=attr.x<1.5?.00071:.0068;
    float extinction=depth*density+min(2.4,depth*.007)*exp(-max(world.z,0.)/(attr.x<1.5?48.:3.5));
    c=mix(c,fog,1.-exp(-extinction));
    c+=vec3(1.,.588,.255)*.0085/(glow*glow+.018);
    color=vec4(c,1.);
}
