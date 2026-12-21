float tm=driver.x;
float born=seed.x*5.15-1.42;
float age=tm-born;
float3 center;
float scale;
if(PASS==2){
    center=float3((uvA.x-.50)*33.-.88*tm,uvA.y*58.-8.+.41*tm,frac(seed.x-tm*.065)*12.);
    scale=(.002+.008*pow(uvB.x,5.))*smoothstep(100.,390.,length(cameraPosition-center*100.));
}else{
    if(age<0. || age>1.50)return float3(0,0,-23000)-P;
    float q=max(0.,born-.35);
    float h=min(q,.70);
    float u=saturate((born-1.06)/1.44);
    float v=saturate((born-2.39)/1.53);
    float angle=atan(1.38*(.5*h*h/.7+q-h)/(10.3-1.10*max(0.,born-1.)+1.50*max(0.,born-2.45)))+.295*u*u*u*(10.+u*(6.*u-15.))-.264*v*v*v*(10.+v*(6.*v-15.));
    float X=1.38*(h*h*h/4.2+.5*q*(q-h));
    float side=seed.y>.5?1.:-1.;
    float axle=uvA.x>.185?.97:-1.47;
    float s=side*(.80+.20*(uvB.y-.5));
    float power=.41+.51*smoothstep(1.10,2.25,born)+.37*exp(-pow(abs(born-2.58)/.51,2.));
    float3 start=float3(X+s*cos(angle)-axle*sin(angle),born*10.3-.55*pow(max(0.,born-1.),2.)+.75*pow(max(0.,born-2.45),2.)-s*sin(angle)-axle*cos(angle),.061);
    float3 vel=float3(side*(1.2+uvB.x*4.8)-7.*sin(angle),-1.-uvB.y*5.,(.44+uvA.y*uvA.y*6.2)*power*(axle<0.?.48:1.));
    float drag=PASS==1?2.54:1.82;
    float dt=(1.-exp(-drag*age))/drag;
    center=start+vel*dt;
    center.z-=(PASS==1?4.4:9.81)*(age-dt)/drag;
    float fade=smoothstep(.0,.046,age)*(1.-smoothstep(.41,1.46,age));
    if(PASS==1){
        center.z=max(.035,center.z*.91);
        scale=(.32+.67*uvA.x)*(.25+dt*4.05)*fade*power;
        if(axle<0.)scale*=.49;
        center.z+=.14*dt;
    }else{
        if(center.z<.004)return float3(0,0,-23000)-P;
        scale=(.002+.008*pow(uvB.x,6.))*fade;
    }
}
float3 look=normalize(cameraPosition-center*100.);
float3 across=normalize(cross(look,float3(0,0,1.)));
float3 up=cross(across,look);
return 100.*(center+((tc.x*2.-1.)*across+(tc.y*2.-1.)*up)*scale)-P;
