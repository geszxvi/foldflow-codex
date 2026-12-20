#version 430
uniform vec3 cam,axis,roof,dir;
uniform float focal;
uniform int lightPass;
in vec3 xyz;
in vec3 normal;
in vec2 material;
in vec4 place;
in vec2 rotateBy;
out vec3 world,norm;
out vec2 attr;
void main(){
    vec3 loc=xyz;
    mat2 R=mat2(rotateBy.x,rotateBy.y,-rotateBy.y,rotateBy.x);
    loc.xy=R*loc.xy;
    world=loc*place.w+place.xyz;
    vec3 rel=world-cam;
    norm=vec3(R*normal.xy,normal.z);
    attr=material;
    float depth=dot(rel,dir);
    gl_Position=vec4(vec2(dot(rel,axis),-dot(rel,roof))*focal/vec2(1128.,1260.),depth*1.00013-.5,depth);
    if(lightPass!=0){
        vec2 landing=world.xy+world.z*vec2(.413,.91)/.297;
        gl_Position=vec4((landing+vec2(0,20))/vec2(26.,55.),.9-world.z*.07,1.);
    }
}
