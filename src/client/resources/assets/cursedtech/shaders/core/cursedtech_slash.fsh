#version 150
in vec2 uv;
in vec4 tint;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int SlashQuality;
out vec4 fragColor;
uniform float HdrEmission;
vec3 ctEmission(vec3 rgb, float alpha, float boost) {
    rgb = clamp(rgb,0.0,1.0);
    float peak = max(rgb.r,max(rgb.g,rgb.b));
    return rgb * (1.0 + HdrEmission * boost * smoothstep(.5,.95,peak) * smoothstep(.12,.75,alpha));
}

float ctGaussian(float x){return exp(-x*x);}
float ctHash(float x){return fract(sin(x*127.1+31.7)*43758.5453);}
float ctJagged(float x){
    float cell=floor(x),f=fract(x);
    return mix(ctHash(cell),ctHash(cell+1.0),smoothstep(.0,.32,f))-.5;
}
void main(){
    int mode=int(floor((uv.x+.01)/2.0));
    vec2 q=vec2(uv.x-float(mode*2),uv.y);
    float age=clamp(tint.r,0.0,1.0);
    float t=GameTime*2400.0;
    float a=0.0;
    vec3 col=vec3(0);
    if(mode==0){
        float x=q.x,y=q.y*2.0-1.0;
        // Stationary jagged contour with subtle animated tension, rather than a moving laser texture.
        float curve=.075*ctJagged(x*34.0)+.030*sin(x*91.0+t*.8);
        if(SlashQuality>=2)curve+=.024*ctJagged(x*93.0);
        if(SlashQuality>=3)curve+=.012*ctJagged(x*177.0);
        float dist=abs(y-curve);
        float tip=smoothstep(.0,.025,x)*(1.0-smoothstep(.96,1.0,x));
        float w=(.145+.035*sin(x*71.0))*(1.0-.65*age)*tip+.008;
        float core=(1.0-smoothstep(w*.72,w,dist))*.97;
        float edge=ctGaussian((dist-w)*mix(49.0,77.0,age));
        float halo=ctGaussian((dist-w)*9.0)*.20;
        float pulse=ctGaussian((x-age*1.25)*15.0)*(1.0-age);
        float whiteHot=clamp(edge*(.83+.17*sin(x*150.0-t*3.0))+pulse*.35,0.0,1.0);
        float split=ctGaussian((dist-w-.09-.04*ctJagged(x*42.0))*39.0);
        split*=smoothstep(.24,.74,.5+.5*sin(x*97.0+t*.45));
        float crack=0.0;
        if(SlashQuality>=2){
            float cell=floor(x*24.0);
            float local=fract(x*24.0);
            float branch=abs(dist-w-(.11+.18*ctHash(cell))*local);
            crack=ctGaussian(branch*65.0)*smoothstep(.40,.85,ctHash(cell+9.0))*(1.0-local);
        }
        vec3 dark=vec3(.012,.002,.018);
        vec3 aura=vec3(.60,.065,.16);
        vec3 silver=vec3(.96,.91,1.0);
        float darkA=core;
        float lightA=clamp(edge+halo+split*.52+crack*.62,0.0,1.0);
        col=mix(aura,silver,whiteHot);
        col=mix(col,dark,darkA*(1.0-edge*.93));
        col=mix(col,vec3(.97,.58,.67),crack*.42);
        a=max(darkA,lightA)*tip;
    }else if(mode==2 || mode==3){
        bool heavy=mode==3;
        float x=q.x,y=q.y*2.0-1.0;
        float tip=smoothstep(.0,.13,x)*(1.0-smoothstep(.87,1.0,x));
        float bend=(heavy?.10:.52)*(1.0-4.0*(x-.5)*(x-.5))-.18;
        if(heavy)bend+=.055*ctJagged(x*23.0);
        float dist=abs(y-bend);
        float w=(heavy?.19:.075)*tip*(1.0-.55*age)+.012;
        float dark=1.0-smoothstep(w*.72,w,dist);
        float rim=ctGaussian((dist-w)*(heavy?33.0:48.0));
        float halo=ctGaussian((dist-w)*(heavy?7.0:12.0))*(heavy?.34:.19);
        float hair=0.0;
        if(heavy && SlashQuality>=2)hair=ctGaussian((dist-w-.15-.03*ctJagged(x*42.0))*31.0)*.35;
        col=mix(vec3(.64,.025,.065),vec3(.99,.94,.93),clamp(rim+hair*.35,0.0,1.0));
        col=mix(col,vec3(.012,.002,.006),dark*(1.0-rim*.94));
        a=max(dark*.88,rim+halo+hair)*tip;
    }else{
        vec2 p=q*2.0-1.0;
        float r=length(p);
        if(r>=1.0)discard;
        float angle=r<.001?0.0:atan(p.y,p.x);
        float ridge=ctGaussian((p.y+.15*sin(p.x*6.0))*35.0)*(1.0-smoothstep(.55,.95,abs(p.x)));
        float diagonal=ctGaussian((p.y-p.x*.75)*65.0)*(1.0-smoothstep(.2,.8,r))*.48;
        float ring=ctGaussian((r-(.25+.60*age)+.012*sin(angle*11.0+t))*31.0);
        col=mix(vec3(.67,.065,.18),vec3(.99,.96,1.0),clamp(ridge+diagonal+ring*.45,0.0,1.0));
        a=(ridge+diagonal+ring*.48+ctGaussian(r*3.3)*.19)*(1.0-smoothstep(.83,1.0,r));
    }
    a=clamp(a*tint.a*ColorModulator.a,0.0,1.0);
    if(a<.008)discard;
    fragColor=vec4(ctEmission(col*ColorModulator.rgb,a,1.15),a);
}
