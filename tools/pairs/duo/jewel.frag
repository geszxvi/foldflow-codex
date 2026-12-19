#version 430
uniform vec4 facets[PLANECOUNT];
uniform float grow,unfold;
in vec3 localPos,N,P;
flat in vec3 scale;
flat in mat3 M;
flat in float type;
out vec4 color;
float sq(float a){return a*a;}
float mask(float v,float w){return 1.-smoothstep(w*.92,w*1.08+.005,abs(v));}
vec3 sky(vec3 d,vec3 p){
 float t=grow+2.6*unfold;
 float a=atan(d.x,d.z)+p.x*.76-.38*t;
 float y=d.y+.21*p.y;
 vec3 c=vec3(.006,.009,.012);
 c+=vec3(.94,.83,.66)*mask(sin(a+.37),.29)*mask(y+.15,.67)*4.;
 c+=vec3(.64,.83,1.)*mask(sin(a+1.09),.13)*mask(y+.4,.56)*3.1;
 c+=vec3(1.,.88,.75)*mask(y+.68,.075)*3.;
 c+=vec3(1.,.58,.22)*mask(y-.73,.22)*(.22+.21*cos(a*14.));
 c+=vec3(1.,.9,.75)*mask(sin(a-.65),.027)*4.;
 c+=vec3(1.,.7,.32)*mask(sin(a*5.+y*4.),.153)*mask(sin(y*12.+a),.32)*5.;
 c+=vec3(.26,.65,.82)*max(-y,0.)*.6;
 c+=vec3(1.,.81,.49)*pow(max(0.,dot(d,normalize(vec3(.4,.6,.51)))),101.)*25.;
 return c;
}
void main(){
 vec3 ray=normalize(P-vec3(0,0,4.76));
 vec3 norm=normalize(M*(N/scale));
 if(dot(norm,ray)>0.)norm=-norm;
 vec3 r=reflect(ray,norm);
 vec3 c=sky(r,P);
 float F=pow(1.-abs(dot(ray,norm)),5.);
 if(type<.5){
   c*=mix(vec3(1.,.539,.131),vec3(1.,.87,.62),F)*.86;
   c+=vec3(.067,.029,.004)*(.55+.45*norm.z);
 }else{
   bool ruby=type>1.5;
   vec3 tint=ruby?vec3(.984,.019,.082):vec3(.934,.75,.49);
   float eta=ruby?1.77:1.75;
   vec3 d=transpose(M)*refract(ray,norm,1./eta);
   vec3 orig=localPos;
   vec3 acc=vec3(0.),through=vec3(.88);
   c*=.052+.94*F;
   for(int j=0;j<6;j++){
     vec3 k=d/scale;
     vec3 v=vec3(0,0,1);
     float h=1e5;
     for(int i=0;i<PLANECOUNT;i++){
       vec4 plane=facets[i];
       float dp=dot(k,plane.xyz);
       float dist=(plane.w-dot(orig,plane.xyz))/max(.000001,dp);
       if(dp>.00001 && dist<h){h=dist;v=plane.xyz;}
     }
     orig+=h*k;
     vec3 normal=normalize(v/scale);
     through*=pow(tint,vec3(max(.08,h/scale.z)));
     vec3 x=refract(d,-normal,eta);
     if(dot(x,x)>.001){
        float f=.084+.91*pow(1.-abs(dot(x,normal)),5.);
        acc+=through*sky(M*x,P+M*(orig*scale))*(1.-f);
        through*=f;
        if(max(through.r,through.g)<.025)break;
     }
     d=reflect(d,normal);
   }
   c+=acc*.42+through*sky(M*d,P)*.34;
   c+=ruby?vec3(.04,.0007,.002):vec3(.014,.009,.005);
 }
 float light=.47+.62*smoothstep(-.46,.29,-P.x-.6*P.y+.37*sin(5.*unfold+grow*2.));
 c*=light;
 color=vec4(min(c,vec3(19.)),1.);
}
