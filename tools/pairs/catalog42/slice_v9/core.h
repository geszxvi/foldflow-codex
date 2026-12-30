// Continuous rounded silver profile in spiral coordinates. Use projected
// pitch and height of the raised face, fading to the original mesh outside.
void silver(float angle,float pitch,float scale,float xoff,float yoff){
 float cx=W*.5f+xoff*scale,cy=H*.5f-yoff*scale;
 float ca=cosf(angle),sa=sinf(angle),cp=cosf(pitch),sp=sinf(pitch);
 for(int y=max(0,int(cy-.88f*scale));y<min(H,int(cy+.88f*scale));++y)
 for(int x=max(0,int(cx-.88f*scale));x<min(W,int(cx+.88f*scale));++x){
  float X=(x-cx)/scale,Y=(cy-y)/scale;
  float u=X*ca+Y*sa,v=(Y*ca-X*sa)/cp;
  if(u*u+v*v>.77f)continue;
  float r=sqrtf(u*u+v*v);
  float height=.206f*r/sqrtf(r*r+.0225f);
  v+=height*sp/cp;
  r=sqrtf(u*u+v*v);
  if(r>=.82f)continue;
  float blend=smooth((.82f-r)/.32f);
  float a=atan2f(v,u);
  float phase=(a-2.18f*logf(.20f+r)-.224f*height)*29.f/tau;
  float d=phase-roundf(phase);
  float width=1.f+.42f*expf(-7*r);
  d/=width;
  float body=bell((d+.027f)*8.f),edge=bell((d-.052f)*15.f);
  float l=141*body+155*edge+95*bell((d+.053f)*23.f)+12*bell((d+.15f)*7);
  float fade=smooth((r*scale-4)/18);
  l=56+(l-56)*fade;
  float blue=1.0f+.10f*(1-edge);
  RGB &p=img[y*W+x];
  auto mix=[&](float f,int old){return (unsigned char)clamp(old+blend*(f-old)+.5f,0.f,255.f);};
  p={mix(.955f*l,p.r),mix(.982f*l,p.g),mix(l*blue,p.b)};
 }
}
