#version 430
uniform vec3 cam;
uniform sampler2D noiseTex;
uniform sampler2D roadgrain;
in vec3 world,norm;
in vec2 attr;
out vec4 color;
void main(){
    if(world.z<0.)discard;
    vec3 n=normalize(norm);
    float d=distance(world,cam);
    vec3 view=normalize(world-cam);
    float r=texture(roadgrain,world.xy*.11).x;
    float f=texture(noiseTex,world.xy*.015).r;
    float q=.78+.10*r+.06*f;
    vec3 sun=normalize(vec3(-.413,-.91,.236));
    vec3 c=vec3(.62,.694,.773)*q*(.8+.24*n.z);
    c+=vec3(.511,.344,.20)*max(.0,dot(n,sun))*attr.y;
    c+=vec3(.73,.375,.145)*exp(-length(view-sun)*5.5);
    c=mix(vec3(.682,.725,.777),c,smoothstep(.0,.38,world.z));
    if(attr.x>2.5){
        c=(world.z<1.38 && world.z>1.02) || world.z>1.526 ? vec3(.805,.194,.04):vec3(.764,.745,.692);
        c*=.53+.42*max(.0,dot(n,sun))+.12*abs(n.y);
    }
    float haze=1.-exp(-d*.012);
    color=vec4(mix(c,vec3(.735,.774,.807),haze),1.);
}
