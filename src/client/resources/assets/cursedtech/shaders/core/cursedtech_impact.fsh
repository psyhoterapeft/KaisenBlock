#version 150
in vec2 uv;
in vec4 tint;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int ImpactQuality;
out vec4 fragColor;
float ctGauss(float x){return exp(-x*x);}
float ctHash(float x){return fract(sin(x*127.1+31.7)*43758.5453);}
float ctJag(float x){float f=fract(x);return mix(ctHash(floor(x)),ctHash(floor(x)+1.0),smoothstep(0.0,1.0,f))-.5;}
void main(){
 int mode=int(floor((uv.x+.01)/2.0));
 vec2 q=vec2(uv.x-float(mode*2),uv.y),p=q*2.0-1.0;
 float age=tint.r,t=GameTime*2400.0,a=0.0;vec3 color=vec3(0);
 if(mode<=2){
  float r=length(p);if(r>=1.0)discard;
  float angle=r<.001?0.0:atan(p.y,p.x);
  float mask=1.0-smoothstep(.82,1.0,r);
  float ray=pow(max(0.0,.5+.5*cos(angle*(mode==0?11.0:7.0)+sin(angle*3.0)*2.1)),12.0);
  float burst=ray*ctGauss(r*1.6)*(1.0-smoothstep(.6,1.0,r));
  float rim=ctGauss((r-(.33+.48*age)-.035*sin(angle*9.0+t*.3))*28.0);
  float center=ctGauss(r*(mode==0?8.0:12.0))*(1.0-age);
  if(mode==0){
   float black=ctGauss(r*4.5)*(1.0-age*.65);
   float darkRays=burst*.94;
   float hot=ctGauss((r-.21)*17.0)*(1.0-age);
   float thread=ctGauss((r-.48-.10*sin(angle*5.0))*42.0)*ray;
   color=mix(vec3(.77,.008,.035),vec3(1,.83,.76),clamp(hot+thread*.6,0.0,1.0));
   color=mix(color,vec3(.008,.001,.006),clamp(black+darkRays*.80,0.0,1.0));
   a=max(black,max(darkRays,hot*.9+rim*.58+thread*.5))*mask;
  }else if(mode==2){
   float halo=ctGauss((r-(.33+.48*age))*8.0)*.22;
   float inner=ctGauss((r-(.12+.40*age))*35.0)*.45;
   color=mix(vec3(.10,.40,.96),vec3(.88,.97,1),clamp(center+rim*.82+burst*.42,0.0,1.0));
   a=(rim*.85+inner+burst*.48+center+halo)*mask;
  }else{
   color=mix(vec3(.98,.29,.34),vec3(1,.96,.87),clamp(center+burst*.72+rim*.32,0.0,1.0));
   a=(center+burst*.95+rim*.28)*mask;
  }
 }else{
  float x=q.x,z=abs(p.y-(mode==3?.15*ctJag(x*9.0):.10*sin(x*5.0)));
  float tip=1.0-smoothstep(.78,1.0,x);
  float w=(mode==3?.15:.07)*tip+.008;
  float core=ctGauss(z*18.0),edge=ctGauss((z-w)*20.0),halo=ctGauss(z*4.2)*.24;
  if(mode==3){
   float black=1.0-smoothstep(w*.72,w,z);
   color=mix(vec3(.96,.012,.048),vec3(.014,.001,.005),black);
   color=mix(color,vec3(1,.68,.60),edge*.49);
   a=max(black,edge+halo)*tip;
  }else{
   color=mix(mode==4?vec3(.18,.48,1):vec3(1,.32,.41),vec3(1,.96,.90),core);
   a=(core+halo)*tip;
  }
  if(ImpactQuality>=2)a+=ctGauss((z-.36)*28.0)*.11*tip;
 }
 a=clamp(a*tint.a*ColorModulator.a,0.0,1.0);
 if(a<.008)discard;
 fragColor=vec4(clamp(color*ColorModulator.rgb,0.0,1.0),a);
}
