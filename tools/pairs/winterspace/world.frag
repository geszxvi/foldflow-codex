#version 430
uniform float t,train;uniform int express;
uniform sampler2D randTex;
uniform sampler3D glow;
in vec3 pos,N,V;
in float depth,tone;
flat in int kind;
out vec4 frag;
#define sat(x) clamp(x,0.,1.)
float noise(vec2 p){return textureLod(randTex,p/1024.,0.).x;}
float fall(float a){return exp(-abs(a));}
vec3 skybox(vec3 r){
    float angle=atan(r.z,r.x);
    vec2 p=vec2(angle*3.,r.y*11.);
    vec2 f=fract(p)-.5;
    float light=smoothstep(.57,.98,noise(floor(p)+78.31));
    vec3 c=vec3(.046,.072,.126)*smoothstep(-.21,.33,r.y)+vec3(.26,.41,.69)*smoothstep(.07,.58,-r.y);
    c+=vec3(1.,.42,.09)*light*15.*exp(-dot(f,f)*52.);
    c+=vec3(1.,.95,.85)*6.*pow(max(0.,dot(r,normalize(vec3(-.72,.69,.32)))),22.);
    return c;
}
void main(){
    vec3 F=normalize(cross(dFdx(pos),dFdy(pos)));
    vec3 normal=dot(N,N)>.01?normalize(N):F;
    vec3 eye=normalize(V);
    if(dot(normal,eye)<0.)normal=-normal;
    vec3 moon=normalize(vec3(-.51,.91,-.36));
    float diff=sat(dot(normal,moon));
    float glancing=1.-sat(dot(eye,normal));
    float rim=glancing*glancing;
    vec3 warm=vec3(1.,.392,.083);
    float r=length(pos.xz);
    vec3 uvw=(pos+vec3(6.,0.,4.))/vec3(12.,8.,8.);
    float exposure=texture(glow,uvw).x*(1.-smoothstep(5.5,6.,abs(pos.x)))*(1.-smoothstep(3.52,4.,abs(pos.z)));
    float ground=exp(-abs(pos.y)*1.5);
    float tree=exp(-abs(r-1.6)*1.2);
    float lantern=length(vec2(abs(pos.x)-2.18,pos.z-2.72));
    float lamp=exp(-1.35*lantern);
    float window=length(vec2(abs(pos.x)-3.9,pos.z+1.79));
    float pool=.167*tree+.71*lamp+.56*exp(-window);
    vec3 illumination=vec3(.013,.029,.081)*(.55+.45*normal.y)+vec3(.095,.178,.33)*diff;
    illumination+=warm*(exposure*.34+ground*pool*.6);
    vec3 c=illumination;
    vec2 p=pos.xz+pos.y*vec2(.042,1.31);
    float flicker=.68+.32*cos(3.*pos.y+pos.x*3.1+t*6.);
    if(express==1)illumination=vec3(.026,.06,.139)*(.49+.85*diff)+vec3(.09,.058,.066)*pow(sat(dot(normal,normalize(vec3(-.2,.22,-.95)))),3.);
    else illumination+=warm*.46*exp(-length((pos-vec3(4.2,1.3,-2.16))*vec3(.51,.89,.64)));
    c=illumination;
    if(kind==0||kind==15){
        float grit=noise(p*148.);
        float rough=noise(p*25.)*.63+.36*noise(p*6.);
        float twinkle=pow(sat(grit+.09),18.)*pow(sat(cos(rough*33.+t*7.)),18.);
        c*=.64+.29*rough+.117*grit;
        if(kind==0 && r<2.1)c*=vec3(.83,.88,1.)*(.46+.54*normal.y);
        c+=vec3(.05,.082,.14)*rim+twinkle*.26;
        if(kind==15&&express==1){
           c*=.49+.12*noise(pos.xz*.61);
           c+=warm*.099*pow(noise(pos.xz*.62),7.);
        }
        if(kind==15&&express==0){
            float along=smoothstep(.4,2.,pos.z);
            float path=smoothstep(.54,1.46,abs(pos.x+.07*sin(5.*pos.z))+.29*rough);
            c*=.31+.46*path+.18*grit+.18*rough;
            c*=.28+.72*smoothstep(.34,2.,r);
            c*=.84*(.54+.46*smoothstep(0.,.61,abs(pos.z+2.64)+max(0.,abs(pos.x-4.25)-2.11)));
            c+=warm*(lamp*.36*smoothstep(.016,.54,lantern)+tree*.07+exp(-abs(abs(pos.x)-2.74)*2.-abs(pos.z+1.)*2.)*.19);
            c+=vec3(.026,.043,.085)*along*noise(p*vec2(4.,12.));
        }
    }
    else if(kind==16){
        float shade=sat(r/(2.21-pos.y*.277));
        c*=vec3(.082,.325,.206)*tone*(.54+.77*shade);
        c+=vec3(.012,.036,.048)*rim*diff;
        c+=warm*exposure*exposure*.023*rim;
        c*=.74+.23*noise(p*61.);
    }
    else if(kind==1||kind==2||kind==14){
        vec2 uv=vec2(pos.x+pos.z,pos.y);
        float grain=noise(vec2(uv.x*2.,uv.y*122.+.39*sin(12.*uv.x)));
        float carved=abs(fract(pos.y/.142)-.5);
        c*=kind==14?vec3(.57,.58,.63):mix(vec3(.091,.043,.024),vec3(.48,.215,.089),grain)*(kind==1?1.:.55)*(.31+.69*smoothstep(0.,.077,carved));
        c+=warm*.009*grain;
        if(kind==1||kind==2){
            float wx=abs(abs(pos.x)-3.94);
            float wy=pos.y;
            float pane=exp(-abs(wx-1.061)*4.-abs(wy-.78)*2.6)+exp(-abs(wx-1.061)*4.-abs(wy-2.21)*2.6);
            c+=warm*(.126*pane+.021*exp(-abs(wy-1.42)*2.))*(.45+.65*grain);
        }
    }
    else if(kind==5){
        float grain=noise(pos.xy*vec2(18.,2.)+pos.zz*9.);
        float shade=.56+.43*cos(pos.y*4.+pos.x*2.);
        c=vec3(2.3,.76,.158)*(.3+grain*1.03)*shade;
        if(pos.z>1.)c=vec3(2.8,1.17,.23);
    }
    else if(kind==3||kind==4||kind==7||kind==8||kind==12||kind==9||kind==6){
        vec3 refl=reflect(-eye,normal);
        vec3 env=skybox(refl);
        vec3 metal=kind==3?vec3(.053,.06,.081):kind==7?vec3(.85,.012,.014):kind==6||kind==12?vec3(.63,.78,1.):vec3(1.,.52,.112);
        c=(illumination*.55+env*.59+exposure*.041)*metal;
        c+=env*(.038+.48*rim*rim)+warm*exposure*pow(sat(dot(normal,normalize(vec3(.47,.65,.82)))),15.)*2.;
        if(kind==9)c+=warm*.42;
    }
    else if(kind>=30){
        vec2 X=vec2(pos.x+pos.z*.63,pos.y*1.25);
        float b=noise(X*6.)*.53+noise(17.*X)*.27+noise(48.*X)*.2;
        if(b<.278) discard;
        vec3 snow=vec3(.076,.166,.305)*(.27+.89*b+.37*diff);
        c=mix(vec3(.002,.012,.021)*tone,snow,smoothstep(.22,.74,b+(kind==30?.093:-.238)));
        c*=.47+.6*tone;
        c+=warm*.061*exp(-abs(pos.x-6.)*.55-abs(pos.z+2.6)*.58-abs(pos.y-1.6)*.55);
    }
    else if(kind>=20){
        vec3 refl=reflect(-eye,normal);
        float spec=pow(sat(dot(refl,normalize(vec3(-.47,.34,-.81)))),12.);
        vec3 chrome=vec3(.034,.069,.132)*smoothstep(-.11,.16,refl.y)+vec3(.187,.296,.48)*pow(sat(1.-abs(refl.y-.26)),12.)+spec*vec3(.86,.43,.14);
        float plates=noise((pos.xy+pos.zz*1.6)*33.);
        c=vec3(.002,.003,.006)+chrome*(.127+.37*rim)+illumination*.078;
        if(kind==21)c=vec3(.435,.004,.007)*(.19+.43*diff+.25*rim)+.13*chrome;
        if(kind==22)c=vec3(.59,.251,.049)*(.091+.26*diff+1.31*chrome.r+.31*rim);
        c*=.64+.48*plates;
        c+=vec3(.033,.016,.009)*(1.-smoothstep(.0,3.,abs(pos.y-1.42)))*smoothstep(.85,1.29,abs(pos.z));
        if(kind==23)c=vec3(15.,7.,2.);
        if(kind==24)c=vec3(2.31,.743,.115)*(.21+.88*noise(vec2((pos.x-train)*3.,pos.y*1.1+pos.z)));
        if(kind>=25){
            vec2 tile=vec2(pos.x+pos.z,pos.y)*vec2(1.46,2.77);
            tile.x+=.5*mod(floor(tile.y),2.);
            vec2 inBrick=abs(fract(tile)-.5);
            float edge=smoothstep(.401,.495,max(inBrick.x,inBrick.y));
            float val=(.34+.5*noise(floor(tile)+.5)+.22*plates)*(1.-edge*.49);
            c=val*vec3(.021,.042,.083)*(kind==26?.18:kind==27?1.24:.75);
            c+=warm*.046*exp(-abs(pos.y)*1.06);
        }
    }
    else if(kind>=10){
        vec3 h=kind==11?vec3(1.,.71,.32):kind==13?vec3(1.,.19,.023):vec3(1.,.49,.12);
        c=h*(3.8+25.*tone*tone)*(.3+.7*flicker);
    }
    if(kind==0 && pos.y<.41 && r>1.8)c*=.85;
    float fog=1.-exp(-(express==1?.005:.015)*max(0.,depth-(express==1?39.:9.)));
    c=mix(c,vec3(.038,.076,.16),fog);
    if(kind==16)c*=tone;
    if(kind==0){
        c+=vec3(.043,.079,.159)*(.33+.84*sat(normal.y));
        if(express==0 && r<2.2 && pos.y>.22){
            c+=vec3(.065,.092,.166)*(.43+sat(normal.y));
            c+=exposure*vec3(.31,.095,.025);
            c*=.56+.61*noise(p*97.)+.34*noise(p*316.);
        }
    }
    if(kind==16)c+=vec3(.006,.011,.021)*max(0.,normal.y);
    frag=vec4(c,depth);
}

