#version 430
uniform vec2 size;
uniform float grow,unfold;
uniform sampler2D randTex;
out vec4 outColor;
#define pi 3.14159265
#define sat(x) clamp(x,0.,1.)
#define S(a,b,x) smoothstep(a,b,x)
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,s,-s,c);}
vec2 coord(){return (gl_FragCoord.xy-size*.5)/1252.;}
float n(vec2 p){return textureLod(randTex,p/1024.,0.).x;}
float fb(vec2 p){
 float r=0.,a=.54;
 for(int i=0;i<6;i++){r+=a*n(p);p=rot(.81)*p*2.08+8.;a*=.51;}return r;
}
float power(float x,float k){return pow(max(x,0.),k);}
vec3 stars(vec2 p,float density){
 vec3 c=vec3(0);
 for(int i=0;i<3;i++){
 vec2 q=rot(float(i)*2.3)*p*(18.+float(i)*44.);
 vec4 h=texelFetch(randTex,ivec2(floor(q))&1023,0);
 vec2 d=(fract(q)-.5-(h.xy-.5)*.8)*(61./(1.+float(i)*2.45));
 float rad=length(d);
 c+=mix(vec3(.44,.67,1.),vec3(1.,.75,.48),h.w)*power(h.z,8.)*(exp(-rad*rad*1.25)+.07*exp(-rad*.5))*density;
 }
 return c;
}
void finish(vec3 c){
 float dith=texelFetch(randTex,ivec2(gl_FragCoord.xy)&1023,0).w-.5;
 outColor=vec4(clamp(c+dith/320.,0.,1.),1.);
}
