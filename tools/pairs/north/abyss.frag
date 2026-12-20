
void main(){
 float u=unfold,t=unfold*4.+grow*.3;
 vec2 wh=vec2(textureSize(vista,0)),s=src;
 vec2 uv=s/wh;
 float water=S(882.,936.,s.y)*S(322.,436.,s.x)*S(1098.,786.,s.x);
 vec2 a=vec2(s.x*.019,s.y*.19);
 float wave=fb(a+vec2(.58*t,-t*1.39));
 float w=wave-.5;
 float pool=s.y-879.;
 float flow1=fb(vec2(s.x*.060,s.y*.011-t*5.2));
 float falls=bell((s.x-698.+(s.y-333.)*.103)/(36.+(s.y-315.)*.063))*S(246.,334.,s.y)*S(899.,761.,s.y);
 s.y+=12.*water*w;
 s.x+=water*8.*w;
 vec3 c=getpic(vista,s/wh,lod);
 vec2 inflow=vec2(s.x*.24,s.y*.037-23.*t);
 float drops=fb(inflow+vec2(flow1,t));
 c+=falls*(drops+flow1-.92)*.26;
 c+=vec3(.23,.66,.85)*water*power(wave,6.)*1.64;
 vec2 foam=(s-vec2(637.,831.))/vec2(135.,57.);
 float mist=fb(foam*2.2+vec2(t,t*.68)+fb(s*.04));
 c+=gauss(foam)*mist*.28;
 vec2 sun=s-vec2(666.,206.);
 float angle=atan(sun.x,sun.y);
 float ray=fb(vec2(angle*26.+t*.42,3.8));
 float haze=bell((angle+.525)*4.)*S(.0,121.,sun.y)*S(854.,454.,sun.y);
 c+=vec3(.68,.86,1.)*ray*ray*haze*(.63+.29*sin(t));
 c+=vec3(.5,.8,1.)*gauss(sun/vec2(128.,179.))*(.21+.19*sin(2.*t));
 float flare=bell((u-.28)*7.);
 c+=vec3(.31,.75,.9)*flare*(.2+.63*gauss((s-vec2(615.,552.))/vec2(389.,527.)));
 c*=.81+.17*S(.1,.79,u);
 finish(grade(c));
}