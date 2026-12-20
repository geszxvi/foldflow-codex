#version 430
uniform vec3 cam,axis,roof,dir,body;
uniform float time,focal,blur;
uniform int layer;
in vec4 spawn;
in vec4 speed;
in vec4 look;
out vec4 value;
out vec2 seed;
out float kind;
out float blurline;
void main(){
    gl_Position=vec4(3,3,3,1);gl_PointSize=1.;
    vec3 loc=spawn.xyz;
    vec3 vel=speed.xyz;
    float radius=speed.w;
    float age=time-spawn.w;
    kind=look.x;
    seed=look.zw;
    blurline=0.;
    float opacity=look.y;
    if(kind<2.){
        if(age<0. || age>1.8)return;
        float w=kind==1.?2.6:1.75;
        float drag=(1.-exp(-age*w))/w;
        loc+=vel*drag;
        loc.z-=(kind==1.?3.7:9.81)*(age-drag)/w;
        if(kind==1.){
            radius*=.23+drag*3.1;
            opacity*=smoothstep(.0,.065,age)*(1.-smoothstep(.21,1.3,age));
            loc.x+=.23*age*sin(age*4.+seed.x*21.);
        }else if(loc.z<0.)return;
    }else if(kind==2.){
        loc+=vel*time;
    }
    vec3 rel=loc-cam;
    float depth=dot(rel,dir);
    if(depth<.14)return;
    float center=dot(vec3(body.xy,.59)-cam,dir);
    float cutoff=center+.25;
    if(kind==1.){
        float front=1.-smoothstep(center-1.6,center+.02,depth);
        opacity*=layer==0?1.-front:front;
        if(opacity<.001)return;
    }else if((layer==0 && depth<cutoff)||(layer==1 && depth>=cutoff))return;
    float width=radius*focal/depth;
    vec2 p=vec2(dot(rel,axis),-dot(rel,roof))*focal/depth;
    if(abs(p.x)>1128.+width ||abs(p.y)>1260.+width)return;
    gl_Position=vec4(p/vec2(1128.,1260.),0.,1.);
    gl_PointSize=clamp(width,1.,720.);
    float lit=seed.x;
    if(kind==1.){
        vec3 col=mix(vec3(.43,.54,.67),vec3(.99,.985,.99),clamp(.19+loc.z*.44+.23*lit,.0,1.));
        vec2 tail=body.xy+vec2(-sin(body.z),cos(body.z))*1.95;
        col+=vec3(.40,-.165,-.122)*exp(-1.7*length(loc-vec3(tail,.7)));
        col+=vec3(.045,.018,.01)*smoothstep(.35,1.8,loc.z);
        if(time<1.8)opacity*=.53+.47*smoothstep(.25,1.8,time);
        if(layer==1){
            float dense=smoothstep(.35,1.12,loc.z);
            opacity*=.83-.49*dense-.145*smoothstep(2.82,3.54,time);
        }
        value=vec4(col,opacity);
    }else if(kind<3.){
        if(kind==2.){
            float defocus=1.-smoothstep(.64,4.,depth);
            gl_PointSize=min(88.,gl_PointSize+defocus*36.);
            opacity*=smoothstep(.4,2.,depth)*(1.-defocus*.91);
        }
        value=vec4(vec3(.68,.77,.87)+lit*.31,opacity*min(width,1.));
        blurline=kind==0.?.2*blur:.0;
    }else value=vec4(look.yzw,1.);
}
