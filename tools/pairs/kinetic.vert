#version 430
uniform vec2 size;
uniform float grow,unfold;
in vec4 vert;
out vec3 world,local;
flat out vec4 paint;
const float PI=3.14159265;
mat2 rot(float a){return mat2(cos(a),sin(a),-sin(a),cos(a));}
float g,f,spread;
float sinc(float x){
    if(abs(x)<.2) return 1.+x*x*(-.1666666667+x*x*(.0083333333-.0001984127*x*x));
    return sin(x)/x;
}
vec3 surface(float u,float v){
    // Roll a wave sheet onto a globe. Reduce curvature to zero as the field opens.
    float curl=1.-spread;
    float lat=1.556*v*curl;
    float lon=PI*u*curl;
    float a=mix(.343*PI,1.56,spread);
    float b=mix(.343*1.556,1.31,spread);
    float s=u*sinc(lon);
    float t=v*sinc(lat);
    float plus=.5*(PI*u+1.556*v)*sinc(.5*(lon+lat));
    float minus=.5*(PI*u-1.556*v)*sinc(.5*(lon-lat));
    vec3 q=vec3(a*s*cos(lat),b*t,.343*(1.-spread)+-a*curl*(plus*plus+minus*minus)/PI);
    float phase=5.1*u+4.4*v+1.24*sin(4.3*v-1.6*u)+7.*(1.-f);
    q.z+=spread*(.195*sin(phase)+.093*sin(7.*u-4.1*v+3.*f)+.037*cos(6.*v-2.*u));
    q.xz=rot((1.-spread)*(-.82+.94*g+.38*f))*q.xz;
    q.yz=rot((1.-spread)*(.31-.54*g)+.11*spread)*q.yz;
    q.xy=rot(-.35+.25*g+.27*f)*q.xy;
    return q;
}
void main(){
    g=grow; f=unfold;
    spread=f*(1.9-.9*f);
    int id=gl_InstanceID;
    float u=(float(id%36)+.5)/18.-1.,v=(float(id/36)+.5)/11.-1.;
    float seed=fract(sin(float(id)*10.837)*1255.513);
    float phase=.5*u+.26*v+.1*sin(6.*v);
    vec3 p=surface(u,v);
    vec3 dx=surface(u+.002,v)-surface(u-.002,v);
    vec3 dy=surface(u,v+.002)-surface(u,v-.002);
    vec3 x=normalize(dx),z=normalize(cross(dx,dy)),y=cross(z,x);
    float gathering=1.-smoothstep(.0,.82+.16*seed,g);
    float sweep=exp(-pow(abs((g-.49)*3.1-phase)*4.,2.));
    float gust=exp(-pow(abs((f-.52)*3.8-phase)*3.6,2.));
    float tilt=.43*gust-.53*sweep+.20*spread*sin(6.*u+4.*v+1.45*sin(4.*v)+8.*(1.-f));
    float sx=length(dx)*6.94,sy=length(dy)*11.36;
    vec3 d=vert.xyz*vec3(sx,sy,min(sx,sy)*1.45);
    d*=mix(.95,.90,spread)*(1.-.55*gathering);
    d.xy=rot(gathering*(seed-.5)*2.)*d.xy;
    d.xz=rot(tilt+gathering*1.45)*d.xz;
    p+=z*(.018*sweep+.049*gust)+gathering*vec3(.06*u,.48*v,.13*(seed-.5));
    p+=x*d.x+y*d.y+z*d.z;
    p.y-=.077*(1.-spread);
    world=p;local=vert.xyz;
    paint=vec4(vert.w,seed,0.,.07*g+.18*f);
    float w=1.-p.z*.24;
    gl_Position=vec4(p.xy*vec2(2520.,-2520.)/size,-p.z*.45,w);
}