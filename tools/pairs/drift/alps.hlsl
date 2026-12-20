struct Alps
{
float rnd(int2 p){
 uint k=uint(p.x)*1597334677u+uint(p.y)*3812015801u;
 k=(k^(k>>16))*0x7feb352du;k=(k^(k>>15))*0x846ca68bu;
 return float(k^(k>>16))*(1./4294967296.);
}
float n(float2 p){
 int2 q=int2(floor(p));
 float2 b=frac(p);b=b*b*(3.-2.*b);
 return lerp(lerp(rnd(q),rnd(q+int2(1,0)),b.x),lerp(rnd(q+int2(0,1)),rnd(q+1),b.x),b.y);
}
float ridge(float2 x,int oct) {
 float2 p=x*.92;
 float h=0., a=.5;
 [loop] for(int i=0;i<oct;i++) {
   float q=abs(2*n(p)-1);
   h+=a*(.36-q);
   p=mul(float2x2(1.58,-1.27,1.27,1.58),p)+3.18;
   a*=.51;
 }
 float2 v=x-float2(.04,1.82);
 float2 w=x-float2(1.45,2.4);
 float2 u=x-float2(-1.22,2.2);
 return h*1.35+max(.045,max(.568-length(u)*.93,max(.67-length(v)*.77,.87-length(w)*.87)))+.03;
}
float cloud(float2 p){
 float h=0., a=.5;
 [unroll] for(int i=0;i<7;i++) {
   h+=n(p)*a;p=mul(float2x2(1.89,-.77,.77,1.89),p);
   a*=.52;
 }
 return h;
}
};
Alps m;
float az=(coord.x-.5)*1.94+.23, alt=(1.-coord.y)*.97;
float3 dir=float3(sin(az)*cos(alt),cos(az)*cos(alt),sin(alt));
float3 sun=normalize(float3(.39,.91,.29));
float sd=length(dir-sun);
float3 haze=float3(.59,.65,.78)+float3(1.,.51,.19)*exp(-sd*4);
float3 sky=lerp(float3(.043,.115,.24),haze,exp(-alt*4.85));
float cloud=m.cloud(dir.xy/(.08+dir.z)*float2(1.08,2.6)+12.45);
sky=lerp(sky,float3(.48,.53,.66)+float3(1,.54,.25)*exp(-sd*2.5),smoothstep(.42,.82,cloud)*.7);
float3 col=sky;
float d=.85;
[loop] for(int j=0;j<90 && d<4.2 && dir.z<.6;j++){
 float3 p=dir*d;
 float gap=p.z-m.ridge(p.xy,7);
 if(gap<.012)gap=p.z-m.ridge(p.xy,11);
 if(gap<.00048){
    float2 e=float2(.00062,0);
    float3 N=normalize(float3(m.ridge(p.xy-e.xy,11)-m.ridge(p.xy+e.xy,11),m.ridge(p.xy-e.yx,11)-m.ridge(p.xy+e.yx,11),2*e.x));
    float snow=smoothstep(.35,.68,N.z+cloud*.1+.1*m.n(p.xy*80.));
    float light=saturate(dot(N,normalize(float3(.85,-.26,.33))));
    float shade=1.;
    [loop] for(int k=1;k<11;k++){
        float len=k*k*.003;
        float3 v=p+normalize(float3(.85,-.26,.33))*len;
        shade=min(shade,saturate((v.z-m.ridge(v.xy,9))*4./len));
    }
    float3 albedo=lerp(float3(.14,.16,.19),float3(.87,.91,.96),snow);
    float3 rock=albedo*(float3(.104,.188,.35)*(.55+.55*N.z)+float3(1.58,.78,.39)*light*shade);
    col=lerp(rock,haze,1.-exp(-.092*d-1.6*exp(-alt*18)));
    break;
 }
 d+=max(.001,gap*.325);
}
col+=float3(1,.48,.21)*(.008/(.001+sd*sd)+9.*(1.-smoothstep(.011,.013,sd)))*smoothstep(.17,.31,alt);
return col;
