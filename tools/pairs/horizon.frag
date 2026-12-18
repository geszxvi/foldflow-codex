
// Schwarzschild orbit in inverse radius. Collect the front disk, lensed underside and photon ring.
vec3 plasma(float r,vec3 point,float t,float side,float beam){
 float a=atan(point.z,point.x);
 vec2 p=vec2(log(r)*16.,a);
 vec2 turn=rot(13.*t*pow(2.85/r,1.35)+p.x*.24)*normalize(point.xz);
 float shear=fb(turn*1.7+p.x*.49);
 float band=p.x+shear*.83;
 float gas=.56*fb(vec2(band*2.,turn.x*2.+turn.y*3.))+.44*fb(turn*3.+band*.7);
 float fil=fb(vec2(band*8.,turn.x*5.-turn.y*6.));
 float fine=n(vec2(band*31.,turn.x*6.));
 float cloud=fb(turn*5.+vec2(band*1.6,band*.1));
 float k=1.47*gas+fil+.13*fine+.6*cloud;
 float heat=exp((k-1.6)*2.65)*1.25*pow(3.2/r,1.96)*side;
 heat*=.4+1.65*beam;
 heat*=S(2.72,3.55,r)* (1.-S(12.,29.,r));
 heat+=.3*exp(-abs(r-2.85)*13.);
 vec3 col=vec3(1.,.291,.052)*heat;
 col+=vec3(.18,.19,.155)*heat*heat*.30;
 return col;
}
void main(){
 float g=grow,u=unfold,t=.39*g+.77*u;
 vec2 p=rot(.52-.23*g-.485*u)*coord();
 float R=.108+.065*g+.202*u;
 float b=max(.0001,length(p)*2.5980762/R);
 vec2 dir=normalize(p+1.e-9);
 float tilt=.71-.35*g-.284*u;
 vec3 eye=vec3(0,sin(tilt),cos(tilt)),axis=vec3(dir.x,dir.y*eye.z,-dir.y*eye.y);
 float angle=atan(eye.y,-axis.y),inv=0.,v=1./b;
 float trans=1.,phi=0.,hit=0.;
 vec3 lit=vec3(0);
 float stepLen=.068;
 for(int k=0;k<144;k++){
   float prev=inv;
   float acc=inv*(1.5*inv-1.);
   inv+=stepLen*(v+.5*stepLen*acc);
   v+=.5*stepLen*(acc+inv*(1.5*inv-1.));
   if(phi+stepLen>=angle){
     float radius=1./max(.0001,mix(prev,inv,(angle-phi)/stepLen));
     if(radius>2.66 && radius<29.){
       vec3 pos=eye*cos(angle)+axis*sin(angle);
       float beam=sat(.5-.5*dir.x);
       vec3 glow=plasma(radius,pos,t,angle>pi?.73:1.,beam);
       lit+=trans*glow;
       float w=S(2.69,3.26,radius)*(1.-S(11.,29.,radius));
       trans*=1.-.94*w;
       hit+=w;
     }
     angle+=pi;
   }
   phi+=stepLen;
   if(inv>1. || inv<0. || trans<.035)break;
 }
 float x=b/2.5980762;
 vec2 sky=dir*(length(p)+.095*min(6.,max(0.,phi-pi+inv*b)))+.033*t;
 float dust=fb(sky*4.+vec2(13.,5.));
 vec3 base=vec3(.014,.019,.037)+vec3(.052,.073,.124)*power(dust,2.)+stars(sky,1.4)*S(1.13,1.75,x);
 base*=S(.99,1.03,x)*trans;
 float halo=exp(-abs(x-1.)*4.3);
 vec3 gold=vec3(1.,.37,.095);
 lit+=gold*(.18*halo+.31*exp(-abs(x-1.)*22.)+2.35*exp(-abs(x-1.)*150.))*(.84-.5*dir.x);
 lit+=gold*.072*exp(-abs(p.y)/(R*.61))*exp(-abs(p.x)/(2.9*R))*S(.95,1.08,x);
 lit+=gold*.019*hit;
 vec3 col=base+pow(1.-exp(-lit*1.16),vec3(.79));
 col*=1.-.27*S(.55,1.3,length(coord()));
 finish(col);
}
