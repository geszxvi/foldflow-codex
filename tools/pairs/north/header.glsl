
uniform sampler2D vista,macroTex;
in vec2 src;
in float lod;
float bell(float x){return exp(-x*x);}
float gauss(vec2 x){return exp(-dot(x,x));}
vec3 getpic(sampler2D pic,vec2 uv,float level){
 vec2 st=uv*textureSize(pic,0);
 vec2 f=fract(st-.5);
 vec2 a=(st-f+f*f*(3.-2.*f))/textureSize(pic,0);
 return textureLod(pic,mix(a,uv,S(-1.7,-.3,level)),max(0.,level)).rgb;
}
vec3 grade(vec3 col){
 vec2 uv=gl_FragCoord.xy/size;
 float v=length((uv-.5)*vec2(.8,1.4));
 return max(vec3(0),col*(1.-.39*S(.39,.84,v)));
}
