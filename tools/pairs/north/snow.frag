#version 430
in vec2 q;
flat in vec4 paint;
flat in float blur;
out vec4 color;
void main(){
 float d=length(q);
 color=vec4(paint.rgb,paint.a*(1.-smoothstep(.07+blur*.55,1.,d)));
}