#version 430
in vec3 silver;
out vec4 color;
void main(){
    vec2 p=gl_PointCoord*2.-1.;
    float d=dot(p,p);
    color=vec4(silver*max(0.,1.-d)*(.8+.58*max(0.,1.-d*3.)),1.);
}
