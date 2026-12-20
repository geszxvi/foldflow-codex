#version 430
in vec4 seed,more;
uniform float grow,unfold;
uniform vec2 size;
out vec2 q;
flat out vec4 paint;
flat out float blur;
void main(){
 float g=grow,u=unfold,t=1.6*g+2.64*u;
 vec3 v=(seed.xyz-.5)*vec3(6.,7.,2.85);
 float angle=more.w*6.283+1.7*t;
 float fac=seed.w*seed.w;
 v.y+=.36*t*(.26+more.y*.68)+.07*sin(angle+4.*v.x);
 v.x+=.115*sin(angle)+.07*cos(v.y*2.+t);
 #if MODE==2
 v.x-=.33*t+.30*sin(u*5.)*u;
 v.z+=2.06+u*.36+g*.23;
 #elif MODE==0
 v.x-=.07*t;
 v.z+=3.57-u*2.35;
 #else
 v.x-=.097*t;
 v.z+=1.84+u*.89+.15*g;
 #endif
 vec2 p=v.xy/max(v.z,.02);
 float amount=1.;
 #if MODE==1
 amount=1.38;
 #endif
 #if MODE==0
 amount=smoothstep(.04,.41,u);
 #endif
 float nearBlur=smoothstep(1.24,.15,v.z);
 float r=(.0021+.0051*fac+.014*nearBlur)/max(.21,v.z);
 #if MODE==1
 r*=1.51;
 #endif
 float alpha=(.14+.72*pow(more.x,1.6))*(1.-.77*nearBlur)*smoothstep(.13,.5,v.z);
 alpha*=.52+.48*pow(.5+.5*sin(angle*1.6+seed.x*29.),3.);
 vec3 col=vec3(.8,.923,1.);
 #if MODE==1
 col=mix(col,vec3(1.,.812,.468),smoothstep(.59,.04,abs(p.y-.047))*more.z);
 #elif MODE==2
 alpha*=.48+.65*u;
 #else
 alpha*=.62;
 #endif
 paint=vec4(col,alpha*amount);
 blur=nearBlur;
 int j=gl_VertexID%6;
 q=vec2(j==0||j==3||j==5?-1.:1.,j==0||j==1||j==3?-1.:1.);
 vec2 x=q*r;
 x.y*=1.+.65*(1.-nearBlur);
 x.x-=x.y*.44;
 gl_Position=vec4((p+x)*2504./size,0.,1.);
}