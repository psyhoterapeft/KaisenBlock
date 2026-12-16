#version 150
in vec2 uv;
in vec4 tint;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int BondQuality;
out vec4 fragColor;
float ctG(float x){return exp(-x*x);}
float ctHash(vec2 p){vec3 h=fract(vec3(p.xyx)*.1031);h+=dot(h,h.yzx+33.33);return fract((h.x+h.y)*h.z);}
float ctNoise(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);
return mix(mix(ctHash(i),ctHash(i+vec2(1,0)),f.x),mix(ctHash(i+vec2(0,1)),ctHash(i+vec2(1,1)),f.x),f.y);}
void main(){
 int mode=int(floor((uv.x+.01)/2.0));
 vec2 q=vec2(uv.x-float(mode*2),uv.y),p=q*2.0-1.0;
 float t=GameTime*2400.0,age=tint.r,x=q.x,a=0.0;
 vec3 accent=mix(vec3(.05,.70,.65),vec3(.92,.20,.57),step(.5,tint.g));
 vec3 pale=mix(vec3(.82,1,.96),vec3(1,.88,.97),step(.5,tint.g)),color=accent;
 if(mode==0){
   float n=ctNoise(vec2(x*19.0-t*3.0,p.y*5.0));
   float z=abs(p.y-.07*sin(x*22.0-t*4.0));
   float w=.43*(.78+.22*n)*(1.0-.45*age);
   float core=ctG(z/max(.08,w*.62)),edge=ctG((z-w)*14.0);
   float filament=ctG((z-.27-.12*sin(x*35.0-t*6.0))*25.0);
   if(BondQuality>=2)filament+=ctG((z-.50-.07*sin(x*61.0+t*5.0))*30.0)*.46;
   float halo=ctG(z*2.8)*.25;
   float mask=smoothstep(0.0,.045,x)*(1.0-smoothstep(.96,1.0,x))*(1.0-smoothstep(.85,1.0,z));
   color=mix(accent,pale,clamp(core*.95+filament*.65,0.0,1.0));
   a=(core*.95+edge*.60+filament*.46+halo)*mask;
 }else if(mode==1){
   float z=abs(p.y-.38*(1.0-4.0*(x-.5)*(x-.5))+.17);
   float tip=smoothstep(0.0,.08,x)*(1.0-smoothstep(.88,1.0,x));
   float w=.07*(1.0-.5*age)+.008;
   float blade=ctG(z*28.0),edge=ctG((z-w)*40.0);
   color=mix(accent,pale,clamp(blade+edge*.7,0.0,1.0));
   a=(blade+edge*.65+ctG(z*6.0)*.20)*tip;
 }else if(mode==2||mode==3){
   float n=ctNoise(vec2(x*7.0-t*.8,p.y*3.0+t*.3));
   float z=abs(p.y-(mode==3?.30:.12)*sin(x*9.0-t*1.6)-(n-.5)*.24);
   float core=ctG(z*(mode==3?12.0:23.0)),halo=ctG(z*4.3)*.26;
   float filament=ctG((z-.16-.06*sin(x*18.0+t))*24.0)*.44;
   float tip=smoothstep(0.0,.10,x)*(1.0-smoothstep(.78,1.0,x));
   color=mix(accent,pale,clamp(core+filament*.4,0.0,1.0));
   a=(core+halo+filament)*tip;
 }else{
   float r=length(p);if(r>=1.0)discard;
   float n=ctNoise(p*10.0+vec2(t*.13,-t*.10));
   if(BondQuality>=2)n=.72*n+.28*ctNoise(p*23.0+vec2(-t*.21,t*.09));
   float veins=ctG((n-.51)*22.0);
   float threads=ctG(sin(p.x*23.0+p.y*11.0+3.0*n+t*.18)*13.0)*.32;
   color=mix(vec3(.032,.014,.047),vec3(.18,.065,.17),n);
   color+=accent*(veins*.19+threads*.21);
   a=(1.0-smoothstep(.88,1.0,r))*.98;
 }
 a=clamp(a*tint.a*ColorModulator.a,0.0,1.0);
 if(a<.008)discard;
 fragColor=vec4(clamp(color*ColorModulator.rgb,0.0,1.0),a);
}
