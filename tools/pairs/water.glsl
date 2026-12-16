uniform float grow,unfold;
uniform vec2 size;
vec2 screen(){return (gl_FragCoord.xy-.5*size)*vec2(1.,-1.)/1260.;}
float hash(vec2 p){
    vec3 q=fract(vec3(p.xyx)*vec3(.1031,.1030,.0973));
    q+=dot(q,q.yzx+33.33);
    return fract((q.x+q.y)*q.z);
}
float noise(vec2 p){
    vec2 i=floor(p),a=fract(p);a=a*a*(3.-2.*a);
    return mix(mix(hash(i),hash(i+vec2(1,0)),a.x),mix(hash(i+vec2(0,1)),hash(i+1.),a.x),a.y);
}
float fb(vec2 p){
    return .52*noise(p)+.28*noise(p*2.15)+.135*noise(p*4.4)+.065*noise(p*9.);
}
vec3 plankton(vec2 p){
    float t=.7*grow+unfold;
    vec3 light=vec3(0.);
    for(int k=0;k<4;k++){
        float l=float(k);
        vec2 uv=p*(8.+l*7.)*(1.+unfold*.45)+vec2(.24,-.33+l*.05)*t*(2.+l)+l*18.7;
        vec2 i=floor(uv);
        float s=hash(i+13.);
        float d=length(fract(uv)-.16-.68*vec2(hash(i+5.),hash(i+27.)));
        float r=.009+.035*pow(s,7.);
        float fade=(.45+.4*sin(5.*t+100.*s))*smoothstep(.59,.93,s);
        light+=(.65*exp(-d*d/(r*r))+.17*exp(-d*19.))*fade*mix(vec3(.16,.76,1.),vec3(.97,.91,.65),step(.88,s));
    }
    return light;
}
