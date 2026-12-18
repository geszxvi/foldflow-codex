#version 430
out vec4 color;
uniform sampler2D lens;
uniform int frost;
void main(){
 vec2 res=textureSize(lens,0),uv=gl_FragCoord.xy/res;
 vec3 c=textureLod(lens,uv,0).rgb;
 vec3 b=vec3(0);
 for(int j=1;j<=8;j++){
    float lvl=float(j);
    vec2 h=.56*exp2(lvl)/res;
    vec3 local=vec3(0.);
    for(int k=0;k<4;k++){
       vec2 q=vec2(k<2?-1.:1.,(k&1)==0?-1.:1.);
       local+=textureLod(lens,uv+h*q,lvl).rgb;
    }
    b+=local*.25*(.012+lvl*.0028);
 }
 c+=b*(frost!=0?.72:.92);
 c=max(c,vec3(0.));
 c=c*(2.51*c+.03)/(c*(2.43*c+.59)+.14);
 c=pow(clamp(c,0.,1.),vec3(.484));
 float grit=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))-.5;
 color=vec4(c+grit/270.,1.);
}