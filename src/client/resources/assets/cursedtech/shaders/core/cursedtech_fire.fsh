#version 150
in vec2 uv;
in vec4 tint;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int FireQuality;
out vec4 fragColor;
uniform float HdrEmission;
vec3 ctEmission(vec3 rgb, float alpha, float boost) {
    rgb = clamp(rgb,0.0,1.0);
    float peak = max(rgb.r,max(rgb.g,rgb.b));
    return rgb * (1.0 + HdrEmission * boost * smoothstep(.5,.95,peak) * smoothstep(.12,.75,alpha));
}

float ctHash(vec2 p){
    vec3 h=fract(vec3(p.xyx)*.1031);
    h+=dot(h,h.yzx+33.33);
    return fract((h.x+h.y)*h.z);
}
float ctValueNoise(vec2 p){
    vec2 i=floor(p),f=fract(p);
    f=f*f*(3.0-2.0*f);
    return mix(mix(ctHash(i),ctHash(i+vec2(1,0)),f.x),
        mix(ctHash(i+vec2(0,1)),ctHash(i+vec2(1,1)),f.x),f.y);
}
float ctFireNoise(vec2 p){
    float n=.57*ctValueNoise(p)+.28*ctValueNoise(p*2.07+3.4);
    if(FireQuality>=2)n+=.11*ctValueNoise(p*4.11-7.3);
    if(FireQuality>=3)n+=.04*ctValueNoise(p*8.15+1.2);
    return n;
}
float ctGauss(float x){return exp(-x*x);}
vec3 ctHeat(float h){
    h=clamp(h,0.0,1.0);
    vec3 c=mix(vec3(.32,.008,.001),vec3(1.0,.13,.009),smoothstep(.0,.40,h));
    c=mix(c,vec3(1.0,.66,.065),smoothstep(.32,.72,h));
    return mix(c,vec3(1.0,.99,.78),smoothstep(.72,1.0,h));
}
void main(){
    int mode=int(floor((uv.x+.01)/2.0));
    vec2 q=vec2(uv.x-float(mode*2),uv.y);
    vec2 p=q*2.0-1.0;
    float t=GameTime*2400.0;
    float a=0.0,heat=0.0;
    vec3 color=vec3(0);
    if(mode==0||mode==2){
        float r=length(p);
        if(r>=1.0)discard;
        float angle=r<.001?0.0:atan(p.y,p.x);
        float n=ctFireNoise(vec2(cos(angle),sin(angle))*3.6+vec2(r*4.0-t*1.6,t*.33));
        float tongues=sin(angle*9.0+r*12.0-t*4.0+n*4.0)*.05;
        float edge=(mode==0?.58:.76)+.19*(n-.38)+tongues;
        float inside=1.0-smoothstep(edge-.10,edge+.07,r);
        float core=exp(-r*r*(mode==0?7.0:3.4));
        float veins=pow(clamp(.5+.5*sin(n*16.0+r*16.0-t*3.0),0.0,1.0),5.0);
        float halo=ctGauss(r*2.25)*(1.0-smoothstep(.78,1.0,r));
        heat=clamp(.24+.54*core+.28*n+.27*veins,0.0,1.0);
        color=ctHeat(heat);
        a=inside*(.70+.30*core)+halo*.27;
        if(mode==2){
            float outer=ctGauss((r-edge-.09)*14.0)*(.20+.65*n);
            a=max(a,outer*.65);
            color=mix(color,ctHeat(.45),outer*.44);
        }
    }else if(mode==1||mode==3){
        float x=clamp(q.x,0.0,1.0), y=p.y;
        bool plume=mode==3;
        float n=ctFireNoise(vec2(x*(plume?5.0:8.0)-t*2.1,y*3.7+t*.13));
        float flow=ctFireNoise(vec2(x*13.0-t*3.2,y*4.8+2.0));
        float envelope=plume?(.92-.53*x)*pow(max(0.0,1.0-x),.42):(.76-.58*x)*pow(max(0.0,1.0-x),.36);
        float bend=(n-.47)*(.10+.49*x);
        float z=abs(y-bend);
        float contour=envelope*(.76+.34*flow);
        float body=1.0-smoothstep(contour*.58,contour+.045,z);
        float spine=ctGauss(z/max(.022,contour*.33));
        float taper=(1.0-smoothstep(.78,1.0,x))*(plume?smoothstep(0.0,.055,x):1.0);
        float filaments=pow(clamp(.5+.5*sin(flow*17.0+x*27.0-t*5.0),0.0,1.0),5.0);
        heat=clamp(.19+.52*spine*(1.0-x*.65)+.26*n+.30*filaments,0.0,1.0);
        color=ctHeat(heat);
        float soft=ctGauss(z/max(.07,envelope*.94))*.20;
        a=(body*(.48+.48*spine)+soft)*taper;
    }else{
        float r=length(p);
        if(r>=1.0||r<.37)discard;
        float ang=atan(p.y,p.x);
        float n=ctFireNoise(vec2(cos(ang),sin(ang))*6.0+vec2(t*.3,r*4.0));
        float edge=.81+(n-.45)*.13;
        float ring=ctGauss((r-edge)*25.0);
        float haze=ctGauss((r-edge)*8.0);
        float inner=ctGauss((r-edge+.15)*23.0)*.35;
        color=ctHeat(.37+ring*.53+n*.15);
        a=(ring*.89+haze*.23+inner)*(1.0-smoothstep(.94,1.0,r));
    }
    a=clamp(a*tint.a*ColorModulator.a,0.0,1.0);
    if(a<.008)discard;
    fragColor=vec4(ctEmission(color*tint.rgb*ColorModulator.rgb,a,1.65),a);
}
