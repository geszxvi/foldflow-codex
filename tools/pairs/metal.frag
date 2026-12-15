#version 430
in vec3 world,local;
flat in vec4 paint;
out vec4 result;
float band(float x,float w){return exp(-abs(x)/w);}
float box(float x,float w){return 1.-smoothstep(.55*w,w,abs(x));}
void main(){
    vec3 n=normalize(cross(dFdx(world),dFdy(world)));
    if(n.z<0.)n=-n;
    float m=paint.x,s=paint.y,t=paint.w;
    bool rings=paint.z>.5;
    if(paint.z<.5 && paint.x==0.)n=normalize(n+vec3(local.xy*.052,0.));
    vec3 view=normalize(vec3(-world.xy,3.8-world.z));
    vec3 r=reflect(-view,n);
    float a=sin(t),b=cos(t);
    r.xy=mat2(b,a,-a,b)*r.xy;
    vec3 light=normalize(r+world*vec3(.48,.35,.11));
    float x=light.x,y=light.y,z=light.z;
    float l=y-.33*x-.21*z;
    float k=x+.33*y+.07*z;
    vec3 cool=vec3(.56,.74,1.),gold=rings?vec3(1.,.46,.096):vec3(1.,.32,.095);
    vec3 chrome=vec3(.90,.955,1.);
    vec3 env=vec3(.024,.031,.048)+cool*.09*max(0.,.65*y+.53*z);
    env+=chrome*(1.86*band(l-.51,.172)+.75*box(l-.52,.11)+.58*band(l-.295,.035))*smoothstep(-.8,.72,z-.42*x);
    env+=cool*(1.83*band(k+.67,.121)+.35*box(k+.52,.16))*smoothstep(-.51,.71,y+.5*z);
    env+=cool*.95*band(l+.76,.098);
    env+=gold*(1.71*band(k-.74,.12)+.48*box(k-.53,.06))*smoothstep(-.6,.6,y+.37*z);
    env+=chrome*(1.55*band(l+.61,.031)+.77*band(k-.46,.041))*smoothstep(-.7,.45,-x);
    float edge=max(abs(local.x),abs(local.y));
    float depth=exp(min(0.,(world.z-.17)*(rings?1.23:1.75)));
    vec3 c=env*(.58+.13*s);
    if(rings){
        float rail=abs(edge-.963);
        float shine=band(world.x+.52*world.y+.29+.28*sin(3.*t),.14);
        c*=vec3(.24,.28,.37);
        c+=shine*(vec3(.34,.34,.32)+1.55*gold*band(rail,.075));
        c+=gold*(.15*band(rail,.032)+.083*band(edge-.87,.044));
    }else{
        c*=.93-.29*smoothstep(.72,1.,edge);
        c+=gold*.042*band(edge-.97,.093);
    }
    if(m==1.)c=env*(rings?vec3(1.46,1.01,.54):chrome*1.5)+vec3(.05);
    if(m==2.)c=env*.12+(rings?gold*.112:vec3(.002));
    if(m==3.)c=gold*(rings?2.6+1.55*sin(5.*world.y+3.*world.x+t):.69)+env*gold;
    c*=depth;
    c*=1.-.86*smoothstep(.29,1.0,world.y);
    c=pow(1.-exp(-1.07*c),vec3(.61));
    float d=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5;
    result=vec4(clamp(c+d/255.,0.,1.),1.);
}