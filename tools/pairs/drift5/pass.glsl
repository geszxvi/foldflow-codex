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
uniform sampler2D lens,land,depthTex,ground,car,plate,noiseTex;
uniform vec3 velocity,turn;
uniform sampler2D clouds,normalMap,ridge,forest,shade;
uniform int stage;
vec3 Sun=normalize(vec3(-.413,-.91,.297));
out vec4 outPixel;
float sm(float x){return smoothstep(0.,1.,x);}
float hash(vec2 p){return textureLod(noiseTex,p/512.,0.).r;}
float arc(float x){
    float v=clamp(x,0.,1.);return v*v*v*(10.-15.*v+6.*v*v);
}
float yaw(float t){
    float q=max(0.,t-.35);
    float k=min(q,.70);
    return atan(1.11*(.5*k*k/.70+q-k)/10.3)+.324*arc((t-1.10)/1.54)-.191*arc((t-2.67)/1.44);
}
float xpos(float t){
    float q=max(0.,t-.35);
    float k=min(q,.70);
    return 1.11*(k*k*k/4.2+.5*q*(q-k));
}
vec3 road(vec3 pos,vec3 rd,float height){
    vec2 p=pos.xy;
    float d=distance(pos,cam);
    float pix=clamp(log2(4096./7.*d/focal*(1.+.19/abs(rd.z))),0.,11.);
    vec2 grad=vec2(0.);
    float n=0.,n2=0.;
    float ff=hash(gl_FragCoord.xy);
    for(int k=0;k<8;k++){
        vec2 st=p+vec2(.004,-.016)*((float(k)+ff)/8.-.5)*blur;
        grad+=(textureLod(normalMap,st*vec2(.235,.085),pix).rg-.5)*.25;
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
    vec3 normal=normalize(vec3(grad*2.7,1.));
    float spec=pow(max(.0,dot(reflect(rd,normal),Sun)),52.);
    snow=mix(vec3(.565,.648,.736)*(1.+grain*.68),snow,.43)+vec3(.473,.23,.055)*spec;
    snow+=vec3(.13)*e-vec3(.23,.208,.165)*min(1.38,tr)*max(0.,.9-grain*2.);
    vec2 stShade=.5+(p+vec2(0,20))/vec2(52.,110.);
    float shadeAmount=textureLod(shade,stShade,2.38).r*.63+textureLod(shade,stShade,3.8).r*.37;
    snow*=1.-shadeAmount*vec3(.24,.199,.127);
    snow*=1.-.89*exp(-2.48*shadow)-.81*contact;
    snow+=vec3(.44,.008,.003)*exp(-1.6*abs(q.y-2.2)-3.*max(0.,abs(q.x)-.68))*(.6+grain);
    float lowbeam=smoothstep(.0,.9,-q.y-2.24)*exp(-.235*abs(q.y+2.9))*exp(-1.6*max(0.,abs(q.x)-.98));
    snow+=vec3(.215,.237,.27)*lowbeam;
    snow+=vec3(.254,.157,.075)*shine*exp(-abs(rd.z)*3.9);
    vec2 castDir=normalize(vec2(.413,.91));
    float lobe=clamp(dot(p-body.xy,castDir),.0,4.4);
    vec2 l=mat2(cos(body.z),-sin(body.z),sin(body.z),cos(body.z))*(p-body.xy-lobe*castDir);
    float sh=length(max(abs(l)-vec2(.52,1.24),vec2(.0)));
    snow*=1.-.24*(1.-smoothstep(.0,.8+lobe*.24,sh))*exp(-lobe*.27);
    return mix(max(snow,vec3(.02,.026,.048)),vec3(.72,.79,.87),smoothstep(10.,150.,d));
}
vec3 spin(vec3 c,vec3 rd,vec2 tc,bool rear){
    float angle=body.z-(rear?0.:-.029*sm((time-.36)/.75)+.303*arc((time-1.36)/1.32)-.135*arc((time-2.65)/1.33));
    vec3 wheel=vec3(body.xy,.355)+vec3(mat2(cos(body.z),sin(body.z),-sin(body.z),cos(body.z))*vec2(.922,rear?.967:-1.47),0.);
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
        float a=float(n)*(rear?.047:.041)*blur;
        vec2 shift=mat2(cos(a),sin(a),-sin(a),cos(a))*k;
        vec3 rel=wheel+shift.x*tang+shift.y*up-cam;
        vec2 uv=vec2(.5)+vec2(dot(rel,axis),-dot(rel,roof))/dot(rel,dir)*2650./vec2(2256.,2520.);
        sum+=textureLod(car,uv,0.).rgb;
    }
    return mix(c,sum/9.,smoothstep(.13,.5,facing)*(1.-smoothstep(.24,.35,dist))*.95);
}
vec3 landscape(vec3 rd,float az,float alt){
    float sd=length(rd-Sun);
    float h=max(.0,alt);
    vec3 sky=textureLod(clouds,vec2(.606+(.427-az)/6.283,.5-h*.218),.62).rgb;
    float lum=dot(sky,vec3(.27,.58,.15));
    float warmth=exp(-h*3.2);
    vec3 blue=vec3(.48,.641,.839)*lum;
    vec3 dusk=vec3(1.11,.791,.565)*lum;
    sky=mix(blue,dusk,smoothstep(.61,.96,lum)*.71+warmth*.24);
    sky+=vec3(.19,.035,-.044)*exp(-abs(h-.26)*7.);
    sky+=vec3(.44,.195,.065)*exp(-sd*4.4);
    sky+=vec3(.99,.88,.62)*(1.-smoothstep(.013,.014,sd));
    float angle=az<-.85?az+6.283:az;
    float valley=1.-smoothstep(.0,.56,abs(angle-1.63));
    float u=angle>1.63?.486+.421*(angle-2.886):.864-.348*(angle-.33);
    float z=.683-1.02*h+.014*cos(angle*3.1)-.116*(1.-smoothstep(.3,1.63,angle))-.368*valley;
    vec3 peak=textureLod(ridge,vec2(u,z),0.).rgb;
    float mask=(1.-smoothstep(.123,.244,peak.b-peak.r))*smoothstep(-.044,.0,u)*(1.-smoothstep(.85,1.,u));
    mask=max(mask,smoothstep(.01,.19,u)*(1.-smoothstep(.85,1.,u))*smoothstep(.486,.56,z));
    mask*=smoothstep(.0,.135,h)*smoothstep(.0,.062,abs(angle-1.63));
    mask*=1.-smoothstep(.408,.527,h);
    float value=dot(peak,vec3(.25,.55,.2));
    vec3 mountain=vec3(.074,.131,.218)+value*vec3(.688,.725,.732);
    mountain+=smoothstep(.64,.88,value)*vec3(.182,.013,-.092)*smoothstep(.04,.31,h);
    float fog=(1.-smoothstep(.005,.23,h))*.61;
    mountain=mix(mountain,vec3(.793,.803,.823),fog);
    mountain+=vec3(.42,.21,.091)*exp(-sd*4.5);
    vec3 result=mix(sky,mountain,mask);
    // Snow-covered woodland at a fixed world-space radius.
    vec3 q=cam+vec3(0.,18.,0.);
    float ray=dot(q.xy,rd.xy);
    float travel=(-ray+sqrt(ray*ray+dot(rd.xy,rd.xy)*(85.*85.-dot(q.xy,q.xy))))/dot(rd.xy,rd.xy);
    vec3 hit=q+rd*travel;
    float theta=atan(-hit.x,-hit.y);
    theta+=theta<-.86?6.283:0.;
    float s=.264+.187*theta;
    float offset=mix(.124,-.072,smoothstep(.595,.725,s));
    float v=.75-(hit.z+1.)/85.*1.16+offset;
    vec3 fir=textureLod(forest,vec2(s,v),.0).rgb;
    float l=dot(fir,vec3(.24,.59,.17));
    float cut=mix(.656,.559,smoothstep(.61,.78,s));
    float maskf=(1.-smoothstep(cut-.158,cut+.027,l))*smoothstep(.14,.28,v);
    maskf=max(maskf,smoothstep(.007,.062,h)*(1.-smoothstep(.07,.14,h)));
    maskf*=smoothstep(-.04,.018,h);
    vec3 woods=mix(vec3(.041,.062,.105),vec3(.677,.724,.789),l*1.44);
    woods=mix(woods,vec3(.737,.784,.814),.21+.46*(1.-smoothstep(.0,.072,h)));
    woods+=vec3(.49,.296,.156)*exp(-sd*5.);
    result=mix(result,woods,maskf);
    result=mix(vec3(.696,.753,.823),result,smoothstep(.008,.111,h));
    return mix(vec3(.702,.739,.797),result,smoothstep(.0,.048,h));
}
void main(){
    vec2 size=vec2(2256.,2520.);
    vec2 uv=gl_FragCoord.xy/size;
    vec2 px=(uv-.5)*size;
    vec3 rd=normalize(dir+(axis*px.x-roof*px.y)/focal);
    float alt=asin(rd.z);
    float az=atan(-rd.x,-rd.y);
    if(stage==0){
        vec3 result=landscape(rd,az,alt);
        if(rd.z<-.001){
            vec3 pos=cam-rd*(cam.z/rd.z);
            result=mix(result,road(pos,rd,cam.z),smoothstep(.001,.024,-rd.z));
        }
        outPixel=vec4(result,1.);
    }else if(stage==3 || stage==4){
        // The entire moving car is a separate in-focus layer; the framebuffer
        // sampled here contains no car pixels, including underneath the silhouette.
        float z=.25/max(.000001,1.000065-texture(depthTex,uv).r);
        if(z>3300. && rd.z<-.001) z=-cam.z/rd.z*dot(dir,rd);
        float focus=dot(vec3(body.xy,.60)-cam,dir);
        if(stage==3){
            float sep=1.-focus/z;
            float disk=sep>0.?smoothstep(.10,.86,sep):.71*smoothstep(.22,1.97,-sep);
            float coc=mix(.40,26.*pow(scale,.63),disk);
            // A circular aperture, with luminance weighting to keep sun glints visible.
            float lod=max(.0,log2(max(1.,.207*coc)));
            vec3 sum=vec3(0);
            float total=0.;
            vec2 v=vec2(1.,0.);
            mat2 spiral=mat2(-.7373689,.6754903,-.6754903,-.7373689);
            for(int i=0;i<64;i++){
                vec2 off=v*sqrt((float(i)+.5)/64.)*coc;
                vec3 rgb=textureLod(land,uv+off/size,lod).rgb;
                float high=dot(rgb,vec3(.27,.59,.14));
                float w=1.+1.9*smoothstep(.745,1.,high);
                sum+=rgb*rgb*w;
                total+=w;
                v=spiral*v;
            }
            outPixel=vec4(sqrt(sum/total),1.);
        }else{
            // Camera translation and rotation give a different smear for each depth.
            vec3 rel=rd*z/dot(rd,dir);
            vec3 delta=velocity+cross(turn,rel);
            vec2 diff=(vec2(dot(delta,axis),-dot(delta,roof))*focal-dot(dir,delta)*px)/z;
            float span=length(diff);
            float maxTrail=197.*sqrt(scale);
            diff*=maxTrail/sqrt(maxTrail*maxTrail+span*span);
            float lod=max(0.,log2(max(1.,length(diff)/39.)));
            vec3 sum=vec3(0.);
            float total=0.;
            for(int i=0;i<41;i++){
                float s=float(i)/40.-.5;
                float w=1.-1.52*s*s;
                vec3 rgb=textureLod(lens,uv+s*diff/size,lod).rgb;
                sum+=rgb*rgb*w;
                total+=w;
            }
            outPixel=vec4(sqrt(sum/total),1.);
        }
    }else if(stage==1){
        vec2 tc=(uv-.5-vec2(0,.112*focal/2520.))/scale+.5+vec2(0,.112*2650./2520.);
        vec4 paint=texture(car,tc);
        vec3 c=spin(spin(paint.rgb,rd,tc,true),rd,tc,false);
        // Keep the solar shadow pattern coherent between the road and body.
        vec3 rayPoint=cam+rd*dot(vec3(body.xy,.62)-cam,dir)/dot(dir,rd);
        vec2 under=rayPoint.xy+clamp(rayPoint.z,.12,1.32)*vec2(.413,.91)/.297;
        float occlusion=textureLod(shade,.5+(under+vec2(0,20))/vec2(52.,110.),4.48).r;
        c*=1.-vec3(.106,.085,.067)*occlusion;
        float red=smoothstep(.35,.68,c.r)*smoothstep(.15,.43,c.r-c.g);
        c=mix(c,vec3(1,.03,.038),.69*red);
        c+=vec3(.98,.01,.004)*red*.36;
        float haze=exp(-length(vec2(az-.405,alt-.285))*5.);
        c+=vec3(.16,.10,.043)*haze;
        float amber=smoothstep(.085,.18,c.r-c.b)*(1.-smoothstep(.13,.25,c.r-c.g));
        c=mix(c,c*vec3(.59,.65,.76),amber*max(0.,dir.y));
        outPixel=vec4(c,paint.a);
    }else{
        float roll=.009*exp(-pow(abs((time-2.62)/.51),2.));
        vec2 shift=mat2(cos(roll),sin(roll),-sin(roll),cos(roll))*px;
        uv=.5+shift/size/(1.+abs(roll)*1.12);
        px=(uv-.5)*size;
        rd=normalize(dir+(axis*px.x-roof*px.y)/focal);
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
            vec3 ray=vec3(body.xy,.704)+front*2.00+vec3(cos(body.z),sin(body.z),.0)*float(k)*.669-cam;
            vec2 center=vec2(dot(ray,axis),-dot(ray,roof))*focal/dot(ray,dir);
            vec2 v=(px-center)*dot(ray,dir)/focal;
            float radius=length(v);
            float optics=.40*exp(-radius*9.)+.114*exp(-radius*2.55)+.13*exp(-abs(v.y)*95.-abs(v.x)*3.1);
            c+=forward*vec3(.70,.886,1.12)*optics;
        }
        c=(c-.41)*1.13+.392;
        c=mix(c,vec3(dot(c,vec3(.29,.57,.14))),.091);
        c*=vec3(1.015,1.,.992);
        float glare=length(rd-Sun);
        c*=1.-.86*pow(length((uv-.5)*vec2(.73,1.26)),2.);
        c+=vec3(1.,.74,.417)*(.32*exp(-glare*26.)+.091*exp(-glare*6.6));
        vec2 anam=vec2(dot(Sun,axis),-dot(Sun,roof))*focal/ max(.02,dot(dir,Sun));
        c+=vec3(.95,.57,.23)*.115*exp(-abs(px.y-anam.y)*.083-abs(px.x-anam.x)*.0025)*smoothstep(.76,.98,dot(Sun,dir));
        c+=.008*(hash(gl_FragCoord.xy)-.5);
        outPixel=vec4(c,1);
    }
}
