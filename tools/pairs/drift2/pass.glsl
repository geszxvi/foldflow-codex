#version 430
uniform vec3 cam;
uniform vec3 dir;
uniform vec3 axis;
uniform vec3 roof;
uniform vec3 body;
uniform float time;
uniform float focal;
uniform float scale;
uniform float blur;
uniform sampler2D land,depthTex,ground,car,plate,noiseTex;
uniform vec3 velocity,turn;
uniform int stage;
vec3 Sun=normalize(vec3(-.413,-.91,.331));
out vec4 outPixel;
float sm(float x){return smoothstep(0.,1.,x);}
float hash(vec2 p){return textureLod(noiseTex,p/512.,0.).r;}
float yaw(float t){return .065*sin(3.3*t-1.3)+.66*sm((t-1.10)/1.20)-.27*sm((t-2.46)/1.26);}
float xpos(float t){return .34*sin(t*2.7)+2.*sm((t-1.43)/2.45);}
vec3 road(vec3 pos,vec3 rd,float height){
    vec2 p=pos.xy;
    float d=distance(pos,cam);
    float pix=clamp(log2(4096./7.*d/focal*(1.+.37/abs(rd.z))),0.,11.);
    float n=0.,n2=0.;
    float ff=hash(gl_FragCoord.xy);
    for(int k=0;k<8;k++){
        vec2 st=p+vec2(.014,-.078)*((float(k)+ff)/8.-.5)*blur;
        n+=textureLod(ground,st*vec2(.235,.085),pix).g*.125;
        n2+=textureLod(ground,st*vec2(.72,.41),pix+1.35).b*.125;
    }
    float grain=(n-.51)*.65+(n2-.58)*.6;
    float powd=hash(p*2.1);
    float tr=0.,e=0.,contact=0.;
    for(int k=0;k<4;k++){
        float side=k%2==0?1.:-1.;
        float axle=k<2?.968:-1.478;
        float age=(p.y-axle)/-10.3;
        float rot=yaw(age);
        float spacing=.803*side;
        vec2 wheel=vec2(spacing*cos(rot)-axle*sin(rot),spacing*sin(rot)+axle*cos(rot));
        age=(p.y-wheel.y)/-10.3;
        rot=yaw(age);
        float delta=abs(p.x-(xpos(age)+spacing*cos(rot)-axle*sin(rot))+.068*grain);
        float a=sm((time-age)*32.);
        tr+=a*(1.-smoothstep(.102,.183,delta))*(.75+.19*sin(153.*delta)+.08*cos(46.*p.y));
        e+=a*exp(-abs(delta-.185)*31.);
        rot=body.z;
        vec2 w=vec2(spacing*cos(rot)-axle*sin(rot),spacing*sin(rot)+axle*cos(rot));
        contact+=exp(-12.*length((p-body.xy-w)*vec2(.9,1.)));
    }
    vec2 q=mat2(cos(body.z),-sin(body.z),sin(body.z),cos(body.z))*(p-body.xy);
    float shadow=length(max(abs(q-vec2(.04,-.2))-vec2(.61,1.64),vec2(0)));
    float shine=pow(max(0.,dot(normalize(rd.xy),normalize(vec2(-.39,-.91)))),12.);
    vec3 snow=vec3(.69,.78,.88)*(1.+grain*.68+.042*(powd-.5))+
        vec3(.3,.18,.08)*shine*(.5-sin(2.*n)*.12+grain*.66);
    snow+=vec3(.13)*e-vec3(.23,.208,.165)*min(1.38,tr)*max(0.,.9-grain*2.);
    snow*=1.-.89*exp(-2.48*shadow)-.81*contact;
    snow+=vec3(.44,.008,.003)*exp(-1.6*abs(q.y-2.2)-3.*max(0.,abs(q.x)-.68))*(.6+grain);
    float lowbeam=smoothstep(.0,.9,-q.y-2.24)*exp(-.235*abs(q.y+2.9))*exp(-1.6*max(0.,abs(q.x)-.98));
    snow+=vec3(.23,.26,.27)*lowbeam;
    return mix(max(snow,vec3(.02,.026,.048)),vec3(.72,.79,.87),smoothstep(10.,150.,d));
}
vec3 spin(vec3 c,vec3 rd,vec2 tc,bool rear){
    float angle=body.z-(rear?0.:.34*sm((time-1.32)/.72)-.15*sm((time-2.67)/.94));
    vec3 wheel=vec3(body.xy,.355)+vec3(mat2(cos(body.z),sin(body.z),-sin(body.z),cos(body.z))*vec2(.938,rear?.968:-1.478),0.);
    vec3 normal=vec3(cos(angle),sin(angle),0);
    vec3 up=vec3(0,0,1),tang=cross(up,normal);
    float facing=dot(-rd,normal);
    if(facing<.13)return c;
    vec3 v=cam-wheel+rd*dot(cam-wheel,normal)/facing;
    float dist=length(v);
    if(dist>.35)return c;
    vec2 k=vec2(dot(tang,v),v.z);
    vec3 sum=c;
    for(int n=-4;n<=4;n++){
        if(n==0)continue;
        float a=float(n)*.028*blur;
        vec2 shift=mat2(cos(a),sin(a),-sin(a),cos(a))*k;
        vec3 rel=wheel+shift.x*tang+shift.y*up-cam;
        vec2 uv=vec2(.5)+vec2(dot(rel,axis),-dot(rel,roof))/dot(rel,dir)*2650./vec2(2256.,2520.);
        sum+=textureLod(car,uv,0.).rgb;
    }
    return mix(c,sum/9.,smoothstep(.13,.5,facing)*(1.-smoothstep(.24,.35,dist))*.95);
}
void main(){
    vec2 size=vec2(2256.,2520.);
    vec2 uv=gl_FragCoord.xy/size;
    vec2 px=(uv-.5)*size;
    vec3 rd=normalize(dir+(axis*px.x-roof*px.y)/focal);
    float alt=asin(rd.z);
    float az=atan(-rd.x,-rd.y);
    if(stage==0){
        float sd=length(rd-Sun);
        float h=max(.0,rd.z);
        vec2 st=rd.xy*vec2(1.37,3.8)/(h+.14);
        float clouds=0.,w=.52;
        for(int j=0;j<7;j++){
            clouds+=w*hash(st+vec2(27.6,18.75)); w*=.538;
            st=mat2(1.74,1.08,-1.08,1.74)*st;
        }
        float west=clamp(dot(rd.xy,Sun.xy)*.5+.5,0.,1.);
        vec3 horizon=mix(vec3(1.,.799,.73),vec3(1.,.811,.611),west);
        vec3 sky=mix(vec3(.031,.175,.369),horizon,exp(-h*2.93));
        vec3 cloud=mix(vec3(1.,.64,.455),vec3(.455,.538,.65),smoothstep(.17,.61,h));
        sky=mix(sky,cloud,.8*smoothstep(.407,.742,clouds));
        sky+=vec3(.96,.565,.284)*(.11*exp(-sd*1.78)+.011/(.016+sd*sd));
        sky+=vec3(1.,.87,.63)*(1.-smoothstep(.011,.016,sd));
        sky=mix(vec3(.674,.747,.851),sky,smoothstep(.0,.076,h));
        vec3 result=sky;
        if(rd.z<-.001){
            vec3 pos=cam-rd*(cam.z/rd.z);
            result=road(pos,rd,cam.z);
        }
        outPixel=vec4(result,1.);
    }else if(stage==3){
        float z=.25/max(.000001,1.000065-texture(depthTex,uv).r);
        if(z>3300. && rd.z<-.001) z=-cam.z/rd.z*dot(dir,rd);
        vec3 rel=rd*z/dot(rd,dir);
        vec3 delta=velocity+cross(turn,rel);
        vec2 diff=(vec2(dot(delta,axis),-dot(delta,roof))*focal-dot(dir,delta)*px)/z/size;
        diff*=min(1.,.017/length(diff));
        float coc=min(3.3,1.26*abs(1.-7./z));
        vec3 c=vec3(0);
        for(int i=0;i<13;i++){
            float j=float(i);
            vec2 off=(j/12.-.5)*diff+vec2(sin(j*2.4),cos(j*2.4))*sqrt(j/12.)*coc/size;
            c+=textureLod(land,uv+off,.21).rgb;
        }
        outPixel=vec4(c/13.,1.);
    }else if(stage==1){
        vec2 tc=(uv-.5-vec2(0,.112*focal/2520.))/scale+.5+vec2(0,.112*2650./2520.);
        vec4 paint=texture(car,tc);
        vec3 c=spin(spin(paint.rgb,rd,tc,true),rd,tc,false);
        float red=smoothstep(.35,.68,c.r)*smoothstep(.15,.43,c.r-c.g);
        c=mix(c,vec3(1,.03,.038),.69*red);
        c+=vec3(.98,.01,.004)*red*.36;
        float haze=exp(-length(vec2(az-.405,alt-.285))*5.);
        c+=vec3(.21,.136,.078)*haze;
        outPixel=vec4(c,paint.a);
    }else{
        vec3 c=texture(plate,uv).rgb;
        float glow=0.;
        for(int i=1;i<=38;i++){
            float r=float(i)/38.;
            vec2 off=vec2(cos(i*2.4),sin(i*2.4))*r*r*104.*scale;
            vec3 v=textureLod(plate,uv+off/size,log2(1.+r*r*25.)).rgb;
            glow+=max(0.,v.r-v.g*1.1-.12)*.032;
        }
        c+=vec3(1.,.017,.006)*glow*.92;
        // Project both LED clusters, with angular light falloff through blowing snow
        vec3 front=vec3(sin(body.z),-cos(body.z),0.);
        float forward=smoothstep(.17,.97,dot(front,-dir));
        for(int k=-1;k<=1;k+=2){
            vec3 ray=vec3(body.xy,.704)+front*1.94+vec3(cos(body.z),sin(body.z),.0)*float(k)*.664-cam;
            vec2 center=vec2(dot(ray,axis),-dot(ray,roof))*focal/dot(ray,dir);
            vec2 v=(px-center)*dot(ray,dir)/focal;
            float radius=length(v);
            float optics=.40*exp(-radius*9.)+.114*exp(-radius*2.55)+.13*exp(-abs(v.y)*95.-abs(v.x)*3.1);
            c+=forward*vec3(.70,.886,1.12)*optics;
        }
        c=(c-.41)*1.088+.395;
        c*=vec3(.98,1.,1.02);
        float glare=length(rd-Sun);
        c*=1.-.86*pow(length((uv-.5)*vec2(.73,1.26)),2.);
        c+=vec3(1.,.74,.417)*(.48*exp(-glare*32.)+.11*exp(-glare*6.6));
        vec2 anam=vec2(dot(Sun,axis),-dot(Sun,roof))*focal/ max(.02,dot(dir,Sun));
        c+=vec3(.95,.57,.23)*.115*exp(-abs(px.y-anam.y)*.083-abs(px.x-anam.x)*.0025)*smoothstep(.76,.98,dot(Sun,dir));
        c+=.008*(hash(gl_FragCoord.xy)-.5);
        outPixel=vec4(c,1);
    }
}
