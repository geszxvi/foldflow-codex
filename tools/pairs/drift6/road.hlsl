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
    for(int k=0;k<2;k++){
        float q=max(0.,t-.35);
        float h=min(q,.70);
        float u=saturate((t-1.10)/1.54);
        float v=saturate((t-2.67)/1.44);
        yaw=atan(1.11*(.5*h*h/.7+q-h)/10.3)+.324*u*u*u*(10.+u*(6.*u-15.))-.191*v*v*v*(10.+v*(6.*v-15.));
        X=1.11*(h*h*h/4.2+.5*q*(q-h));
        t=(p.y+s*sin(yaw)+axle*cos(yaw))/10.3;
    }
    float dx=abs(p.x-X-s*cos(yaw)+axle*sin(yaw)+.07*(n-.37));
    float past=1.-smoothstep(stamp-.036,stamp+.002,t);
    tr+=past*(1.-smoothstep(.11,.18,dx))*(.82+.14*cos(dx*136.));
    edge+=past*exp(-abs(dx-.178)*40.);
}
float f=saturate(.31+.89*n+.168*edge-.199*min(1.5,tr));
return float3(f*.79,f*.88,f);
