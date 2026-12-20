
uniform sampler2D behind;
in vec3 localPos,worldNormal;
in vec2 edge;
flat in vec4 noiseSeed;
void main(){
 float g=grow,u=unfold;
 vec2 p=localPos.xy;
 float r=length(p);
 vec2 screen=gl_FragCoord.xy/size;
 float side=edge.y,chip=noiseSeed.w;
 float n1=fb(p*12.23);
 float n2=fb(p*91.);
 float crack=S(-.13,.09,1.71*g-.397-r+.16*(n1-.45));
 float fresh=bell((r-1.71*g+.38-.1*n2)*7.);
 float focus=length(coord());
 float rim=exp(-edge.x*490.)+.22*exp(-edge.x*57.);
 float glint=n(p*919.);
 vec2 uv=vec2(.489,.452)+p*(.283+.094*g)+vec2(.021,.055)*(1.-g);
 vec3 plane=getpic(macroTex,uv,-.3);
 vec2 rough=vec2(n1,n2)-.5;
 vec3 N=normalize(worldNormal+vec3(rough*(.034+side*.36),0.));
 vec3 eye=normalize(vec3(coord()*.58,1.));
 if(dot(eye,N)>0.)N=-N;
 vec3 refl=reflect(eye,N);
 vec3 trace=refract(eye,N,.754);
 vec2 f=screen+trace.xy*.094+rough*(.047+.036*side);
 float fresnel=power(1.-abs(dot(N,eye)),4.);
 float clear=S(.005,.4,u);
 vec3 light=textureLod(behind,f,5.6-clear*3.1).rgb;
 light.r=textureLod(behind,f+N.xy*.009,5.6-clear*3.1).r;
 vec3 h=textureLod(macroTex,.5+refl.xy*.425,1.43).rgb;
 float spec=pow(abs(dot(refl,normalize(vec3(-.57,-.39,-1.)))),81.);
 vec3 tint=vec3(.18,.79,1.);
 vec3 c=plane*vec3(.71,.96,1.17);
 float beam=.67+.34*sin(4.12*n1+p.x*4.+g*4.);
 c*=vec3(.52,.61,.77)+.31*beam;
 c+=spec*vec3(.48,.81,.98)*(.57+n2);
 c+=vec3(.41,.89,1.)*light*(.064+.123*g+.29*clear);
 c=mix(c,h*1.35+light*vec3(.24,.62,.86),.85*fresnel);
 c+=tint*exp(-r*3.04)*(.14+.34*g+.13*fresh);
 float pat=1.1*(.30+glint*.65+n2*.4);
 c+=vec3(.51,.91,1.)*(rim*pat*crack*(.47+.48*fresh)+fresh*.12*bell(r*2.));
 if(side>.5){
   float b=localPos.z;
   float ore=fb(p*109.+vec2(b*32.,b*11.));
   c=mix(c,light*(.44+ore*.34)*vec3(.61,.95,1.)+h*.71+vec3(.38,.88,1.)*power(ore,3.)*.86,.9);
   c+=vec3(.82,.94,1.)*(.36*pow(1.-abs(N.z),7.)+.43*spec+.63*exp(-b*196.));
 }
 if(chip>.5)c=mix(textureLod(behind,screen,.5).rgb,c,S(.024,.19,u)*(.19+.57*noiseSeed.z));
 float flash=bell((u-.17)*7.);
 c+=vec3(.4,.96,1.)*flash*(.082+.12*rim);
 c*=1.-.37*S(.35,1.27,focus)*(1.-clear);
 finish(c);
}