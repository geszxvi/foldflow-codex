float2 p=pos.xy*.01;
float a=Texture2DSample(ice,iceSampler,p*float2(.21,.081)).g;
float b=Texture2DSample(ice,iceSampler,p*float2(.58,.42)).g;
float n=.68*a+.32*b;
float tr=0.,edge=0.;
for(int j=0;j<4;j++){
    float s=(j%2==0?1.:-1.)*.80;
    float axle=j<2?.968:-1.47;
    float t=(p.y+axle)/10.3;
    float yaw=0.;
    float X=0.;
    for(int k=0;k<4;k++){
        float q=max(0.,t-.35);
        float h=min(q,.70);
        float u=saturate((t-1.06)/1.44);
        float v=saturate((t-2.39)/1.53);
        yaw=atan(1.38*(.5*h*h/.7+q-h)/(10.3-1.10*max(0.,t-1.)+1.50*max(0.,t-2.45)))+.295*u*u*u*(10.+u*(6.*u-15.))-.264*v*v*v*(10.+v*(6.*v-15.));
        X=1.38*(h*h*h/4.2+.5*q*(q-h));
        t=(p.y+s*sin(yaw)+axle*cos(yaw)+.55*pow(max(0.,t-1.),2.)-.75*pow(max(0.,t-2.45),2.))/10.3;
    }
    float dx=abs(p.x-X-s*cos(yaw)+axle*sin(yaw)+.07*(n-.37));
    float past=1.-smoothstep(stamp-.036,stamp+.002,t);
    tr+=past*(1.-smoothstep(.11,.18,dx))*(.82+.14*cos(dx*136.));
    edge+=past*exp(-abs(dx-.178)*40.);
}
float f=saturate(.31+.89*n+.168*edge-.199*min(1.5,tr));
float T=timer.x;
float q=max(0.,T-.35);
float h=min(q,.70);
float u=saturate((T-1.06)/1.44),v=saturate((T-2.39)/1.53);
float aCar=atan(1.38*(.5*h*h/.7+q-h)/(10.3-1.10*max(0.,T-1.)+1.50*max(0.,T-2.45)))+.295*u*u*u*(10.+u*(6.*u-15.))-.264*v*v*v*(10.+v*(6.*v-15.));
float2 delta=p-float2(1.38*(h*h*h/4.2+.5*q*(q-h)),10.3*T-.55*pow(max(0.,T-1.),2.)+.75*pow(max(0.,T-2.45),2.));
float w=abs(dot(delta,float2(cos(aCar),-sin(aCar))));
float l=dot(delta,float2(sin(aCar),cos(aCar)))-.26;
float occl=(1.-smoothstep(.59,1.14,w))*(1.-smoothstep(1.76,2.52,abs(l)));
float patch=length(float2((w-.80)*1.32,abs(l)-1.22));
f*=(1.-.86*occl)*(.15+.85*smoothstep(.04,.39,patch));
return float3(f*.79,f*.88,f);
