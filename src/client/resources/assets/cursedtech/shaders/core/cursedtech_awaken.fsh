#version 150
in vec2 uv;
in vec4 tint;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int AwakenQuality;
out vec4 fragColor;

float ctGauss(float x){return exp(-x*x);}
float ctHash(float x){return fract(sin(x*127.1+31.7)*43758.5453);}
float ctJag(float x){float f=fract(x);return mix(ctHash(floor(x)),ctHash(floor(x)+1.0),smoothstep(0.0,1.0,f))-.5;}
void main(){
    int mode=int(floor((uv.x+.01)/2.0));
    vec2 q=vec2(uv.x-float(mode*2),uv.y);
    float x=q.x,y=q.y*2.0-1.0,age=tint.r,t=GameTime*2400.0;
    float endMask=smoothstep(0.0,.13,x)*(1.0-smoothstep(.72,1.0,x));
    float a=0.0;
    vec3 col=vec3(0);
    if(mode==0){
        float curve=.19*sin(x*5.0+t*.8);
        float z=y-curve;
        float core=ctGauss(z*29.0);
        float twin=ctGauss((abs(z)-.20)*21.0)*.62;
        float haze=ctGauss(z*5.0)*.23;
        col=mix(vec3(.10,.51,.96),vec3(.88,.97,1.0),clamp(core+twin*.58,0.0,1.0));
        a=(core+twin+haze)*endMask;
    }else if(mode==1){
        float z=abs(y-.09*ctJag(x*18.0+t*.5));
        float w=.14*(1.0-.45*age);
        float rim=ctGauss((z-w)*33.0);
        float dark=1.0-smoothstep(w*.72,w,z);
        col=mix(vec3(.62,.016,.045),vec3(1.0,.90,.86),rim);
        col=mix(col,vec3(.018,.002,.006),dark*(1.0-rim));
        a=max(dark*.88,rim+ctGauss(z*4.5)*.24)*endMask;
    }else if(mode==2){
        float drift=.20*sin(x*7.0-t*.9)+.16*ctJag(x*8.0+t*.3);
        float z=y-drift;
        float w=.54-.27*x;
        float ink=ctGauss(z/max(.08,w*.59));
        float veil=ctGauss(z/max(.1,w))*.40;
        float rim=ctGauss((abs(z)-w*.76)*13.0)*(.38+.24*sin(x*21.0-t));
        col=mix(vec3(.019,.007,.047),vec3(.49,.29,.86),clamp(rim+veil*.3,0.0,1.0));
        a=(ink*.72+veil*.32+rim*.45)*endMask;
    }else if(mode==3){
        float z=abs(y-.34*ctJag(x*12.0+floor(t*2.0)));
        float core=ctGauss(z*35.0),edge=ctGauss((z-.11)*20.0);
        col=mix(vec3(.93,.02,.08),vec3(.018,.002,.009),core);
        col=mix(col,vec3(1.0,.77,.71),edge*.82);
        a=(core*.95+edge*.86+ctGauss(z*6.0)*.28)*endMask;
    }else{
        float curve=.24*sin(x*6.0+t*.7);
        float z=y-curve;
        float core=ctGauss(z*15.0);
        float strand=ctGauss((z-.16*sin(x*12.0+t))*26.0)*.64;
        float haze=ctGauss(z*4.8)*.21;
        col=mix(vec3(.52,.28,.84),vec3(.99,.93,1.0),clamp(core+strand*.5,0.0,1.0));
        a=(core+strand+haze)*endMask;
    }
    if(AwakenQuality>=2){
        float filament=ctGauss((abs(y)-.38-.12*ctJag(x*17.0))*29.0);
        a+=filament*endMask*.10;
    }
    a=clamp(a*tint.a*ColorModulator.a,0.0,1.0);
    if(a<.008)discard;
    fragColor=vec4(clamp(col*ColorModulator.rgb,0.0,1.0),a);
}
