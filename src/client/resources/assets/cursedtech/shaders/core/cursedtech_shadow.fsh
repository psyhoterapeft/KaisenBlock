#version 150
in vec2 uv;
in vec4 tint;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int ShadowQuality;
out vec4 fragColor;
float ctHash(vec2 p){vec3 h=fract(vec3(p.xyx)*.1031);h+=dot(h,h.yzx+33.33);return fract((h.x+h.y)*h.z);}
float ctNoise(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);
return mix(mix(ctHash(i),ctHash(i+vec2(1,0)),f.x),mix(ctHash(i+vec2(0,1)),ctHash(i+vec2(1,1)),f.x),f.y);}
float ctInk(vec2 p){float n=.62*ctNoise(p)+.27*ctNoise(p*2.13+7.0);
if(ShadowQuality>=2)n+=.08*ctNoise(p*4.19-3.0);
if(ShadowQuality>=3)n+=.03*ctNoise(p*8.15+4.0);return n;}
float ctGauss(float x){return exp(-x*x);}
void main(){
 int mode=int(floor((uv.x+.01)/2.0));vec2 q=vec2(uv.x-float(mode*2),uv.y),p=q*2.0-1.0;
 float t=GameTime*2400.0,age=tint.r,a=0.0;vec3 color=vec3(0);
 vec3 accent=tint.g>.85?vec3(1,.66,.09):tint.g>.4?vec3(.76,.70,1):vec3(.42,.21,.85);
 if(mode==0||mode==3){
  float r=length(p);if(r>=1.0)discard;
  float n=ctInk(p*(mode==3?8.0:5.0)+vec2(t*.28,-t*.17));
  float warp=ctNoise(p*3.0+vec2(t*.10,3.0));
  float sw=ctInk(p*7.0+vec2(warp*1.5,t*.14));
  float edge=(mode==3?.94:.77)+.12*(n-.5);
  float mask=1.0-smoothstep(edge-.10,edge+.07,r);
  float vein=ctGauss((sw-.49)*22.0);
  float wave=ctGauss((r-(.18+.65*age)+.055*sin(n*14.0+t))*29.0);
  color=mix(vec3(.009,.004,.021),vec3(.12,.038,.24),smoothstep(.20,.75,n));
  color+=accent*vein*(mode==3?.22:.20);
  color+=accent*wave*(mode==3?.06:.43);
  color+=accent*ctGauss((r-edge+.045)*19.0)*.26;
  a=mask*(mode==3?.98:.89);
 }else if(mode==1){
  float n=ctInk(vec2(p.x*3.4-t*.36,p.y*3.2+t*.12));
  float bend=.22*sin(q.x*6.0-t*.7)+(n-.5)*.58;
  float z=abs(p.y-bend),width=.58*(1.0-q.x*.63);
  float body=ctGauss(z/max(.08,width*.69)),rim=ctGauss((z-width*.65)*11.0);
  float fade=smoothstep(.0,.10,q.x)*(1.0-smoothstep(.76,1.0,q.x));
  color=mix(vec3(.015,.006,.035),accent,rim*.68);
  a=(body*.67+rim*.33)*fade;
 }else{
  float z=abs(p.y-.07*sin(q.x*9.0+t));
  float core=ctGauss(z*18.0),halo=ctGauss(z*3.5)*.32;
  color=mix(vec3(.89,.39,.025),vec3(1.0,.99,.80),core);
  a=(core+halo)*(1.0-.45*age);
 }
 a=clamp(a*tint.a*ColorModulator.a,0.0,1.0);
 if(a<.008)discard;
 fragColor=vec4(clamp(color*ColorModulator.rgb,0.0,1.0),a);
}
