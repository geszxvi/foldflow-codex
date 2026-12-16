#version 430
// WATER
in vec3 local;
in vec3 st;
uniform sampler2D iris;
out vec4 color;
void main(){
    vec3 n=normalize(cross(dFdx(local),dFdy(local)));
    if(n.z<0.)n=-n;
    float u=st.x,a=st.y*6.2831853;
    vec2 p=vec2(u*1.74,sin(a)*.176);
    vec2 uv=vec2(.5)+vec2((u-.21)*1.74,-(sin(a)+.11)*.176)/vec2(.15,.10);
    vec3 detail=texture(iris,uv).rgb;
    float stain=fb(p*58.);
    float speck=fb(440.*p);
    float light=max(0.,dot(n,normalize(vec3(.28,.99,.32))));
    float rim=pow(1.-abs(n.z),2.6);
    float caustic=pow(1.-abs(fb(p*26.+unfold*.64)-.5),12.);
    float white=smoothstep(.31,.44,-sin(a)+.28*(stain-.5)+.2*(speck-.5))*(1.-smoothstep(.35,.8,u));
    if(st.z>.5)white=.22+.65*smoothstep(.15,.83,sin(a));
    vec3 base=mix(vec3(.035,.112,.175),vec3(.37,.59,.63),white);
    base*=.43+.75*stain+.47*speck;
    vec3 rgb=base*(.46+1.12*light)+vec3(.06,.27,.39)*light*(.3+caustic*.48);
    rgb+=vec3(.31,.79,.92)*rim*(.12+light);
    if(st.z>.5){rgb*=.7;rgb+=vec3(.02,.07,.095);}
    if(st.z<.5){
        float mouth=.036-.066*smoothstep(.01,.208,u);
        float line=p.y-mouth;
        float pleat=sin((line+.045*sin(7.*u))*347.);
        rgb*=1.-(.28+.26*pleat)*smoothstep(.014,.079,-line)*(1.-smoothstep(.33,.56,u));
        rgb*=1.-.93*exp(-abs(line)*370.)*(1.-smoothstep(.16,.217,u));
        rgb+=vec3(.16,.26,.29)*exp(-abs(line+.006)*522.)*(1.-smoothstep(.14,.20,u));
        float imprint=(1.-smoothstep(.29,.50,max(abs(uv.x-.5),abs(uv.y-.5))))*step(0.,cos(a));
        rgb=mix(rgb,detail*(.84+.27*grow),imprint);
        rgb+=vec3(.32,.54,.60)*smoothstep(.77,.94,speck)*smoothstep(.38,.65,stain);
    }
    vec2 v=screen();
    rgb+=vec3(.035,.27,.41)*pow(max(0.,.58*v.y+.58),2.)*unfold*.32;
    rgb+=vec3(.12,.49,.59)*smoothstep(.04,.44,-local.z);
    color=vec4(rgb+plankton(v),1.);
}
