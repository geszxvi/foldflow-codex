
// Bake a distant terrain panorama in camera-angle coordinates.
float terrain(vec2 p,int N){
 vec2 v=p*.81+vec2(51.,17.);
 float z=0.,a=.54,weight=1.;
 for(int i=0;i<N;i++){
   float h=1.-abs(n(v)*2.-1.);
   h=h*h*weight;
   z+=a*h;
   weight=.29+.71*sat(h*2.7);
   v=rot(1.11)*v*2.14+36.77;
   a*=.488;
 }
 float x=atan(p.x,-p.y);
 float peaks=.72+.32*cos(x*8.6+.5)+.12*sin(14.*x);
 float range=length(p);
 return (z+.136)*peaks*S(1.4,2.44,range)*.92;
}
void main(){
 float a=3.6*(gl_FragCoord.x/8192.-.39);
 float elevation=gl_FragCoord.y/1728.*.79-.19;
 vec2 v=vec2(sin(a),-cos(a));
 float r=1.42;
 outColor=vec4(0.);
 if(elevation>.56)return;
 for(int k=0;k<155;k++){
   float h=r*elevation-terrain(v*r,6);
   if(h<.003){
      for(int j=0;j<6;j++){
         float step=.017*exp2(-float(j));
         if(r*elevation<terrain(v*r,9))r-=step;else r+=step;
      }
      vec2 p=v*r;
      vec2 d=vec2(.0013,0);
      float y=terrain(p,10);
      vec3 N=normalize(vec3(terrain(p-d,10)-terrain(p+d,10),2.*d.x,terrain(p-d.yx,10)-terrain(p+d.yx,10)));
      vec3 sun=normalize(vec3(-.72,.47,.21));
      float shade=1.;
      for(int j=1;j<=9;j++){
         float t=.006*pow(float(j),1.78);
         shade*=1.-.56*S(.0,.015,terrain(p+sun.xz*t,7)-y-sun.y*t);
      }
      float direct=sat(dot(N,sun))*shade;
      float stone=fb(p*281.);
      float frost=S(.236,.54,N.y+.32*stone+.36*elevation);
      float snow=mix(.16,1.,frost);
      outColor=vec4(snow*(.71+.55*stone),direct,sat((r-2.)*.32),1.);return;
   }
   r+=clamp(h*.13,.005,.117);
   if(r>7.)break;
 }
}