#version 150
in vec2 uv;
in vec4 tint;
in vec3 ray;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int ShrineQuality;
uniform float ShrineSeed;
uniform float ShrineAge;
uniform float ShrineWave;
out vec4 fragColor;

float ctHash(vec3 p){
    p=fract(p*.1031);p+=dot(p,p.yzx+33.33);return fract((p.x+p.y)*p.z);
}
float ctNoise(vec3 p){
    vec3 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);
    return mix(mix(mix(ctHash(i),ctHash(i+vec3(1,0,0)),f.x),
        mix(ctHash(i+vec3(0,1,0)),ctHash(i+vec3(1,1,0)),f.x),f.y),
        mix(mix(ctHash(i+vec3(0,0,1)),ctHash(i+vec3(1,0,1)),f.x),
        mix(ctHash(i+vec3(0,1,1)),ctHash(i+vec3(1,1,1)),f.x),f.y),f.z);
}
float ctCloud(vec3 p){
    float n=.57*ctNoise(p)+.28*ctNoise(p*2.08+7.0);
    if(ShrineQuality>=2)n+=.11*ctNoise(p*4.12-3.0);
    if(ShrineQuality>=3)n+=.04*ctNoise(p*8.15+11.0);
    return n;
}
float ctGauss(float x){return exp(-x*x);}
void main(){
    float t=ShrineAge*.05;
    vec3 color;float alpha=tint.a*ColorModulator.a;
    if(uv.x<1.5){
        vec3 d=normalize(ray);
        // Storm clouds in every direction: no flat horizon, stars, floor, or Gojo-style singularity.
        vec3 p=d*vec3(4.0,6.6,4.0)+vec3(ShrineSeed,t*.11,-t*.074);
        float warp=ctNoise(p*.54+3.1);
        float n=ctCloud(p+vec3(warp*.9,-warp*.75,warp*.5));
        float vein=1.0-smoothstep(.018,.085,abs(n-.49));
        float clouds=smoothstep(.22,.72,n);
        float broad=ctCloud(d*2.4+vec3(ShrineSeed*.7,-t*.05,4.0));
        float glow=pow(clamp(broad,0.0,1.0),2.1);
        color=mix(vec3(.016,.002,.006),vec3(.39,.024,.047),clouds);
        color+=vec3(.28,.023,.027)*glow;
        color+=vec3(.16,.022,.031)*vein*clouds;
        // Irregular, distant cuts flash inside the moving storm on server attack pulses.
        float fissure=ctGauss((n-.55)*63.0)*smoothstep(.42,.72,warp);
        color+=vec3(.61,.20,.16)*fissure*ShrineWave*.65;
        float opening=ctGauss((ShrineAge-13.0)*.16);
        color+=vec3(.14,.016,.018)*opening;
    }else{
        vec2 p=vec2(uv.x-2.0,uv.y)*2.0-1.0;
        float n=ctCloud(vec3(p.x*3.3-t*.21,p.y*3.0+t*.08,ShrineSeed));
        float edge=(1.0-smoothstep(.56,1.0,abs(p.x)))*(1.0-smoothstep(.36,1.0,abs(p.y)));
        float wisps=ctGauss((p.y+.15*sin(p.x*5.0+t*.4)+(n-.5)*.8)*2.6);
        alpha*=edge*wisps*smoothstep(.20,.65,n);
        color=mix(vec3(.16,.012,.022),vec3(.55,.075,.065),n);
    }
    if(alpha<.006)discard;
    fragColor=vec4(clamp(color*ColorModulator.rgb,0.0,1.0),alpha);
}
