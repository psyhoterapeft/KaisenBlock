#version 150
in vec2 uv;
in vec4 tint;
in vec3 ray;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int VoidQuality;
uniform float VoidSeed;
uniform vec3 VoidFocus;
uniform float VoidAge;
out vec4 fragColor;

float hash31(vec3 p){
    p=fract(p*.1031);
    p+=dot(p,p.yzx+33.33);
    return fract((p.x+p.y)*p.z);
}
vec3 hash33(vec3 p){
    return vec3(hash31(p),hash31(p+vec3(19.3,7.1,13.7)),hash31(p+vec3(5.2,21.1,3.8)));
}
float ctValueNoise(vec3 p){
    vec3 i=floor(p),f=fract(p);
    f=f*f*(3.0-2.0*f);
    return mix(mix(mix(hash31(i),hash31(i+vec3(1,0,0)),f.x),
                   mix(hash31(i+vec3(0,1,0)),hash31(i+vec3(1,1,0)),f.x),f.y),
               mix(mix(hash31(i+vec3(0,0,1)),hash31(i+vec3(1,0,1)),f.x),
                   mix(hash31(i+vec3(0,1,1)),hash31(i+vec3(1,1,1)),f.x),f.y),f.z);
}
float nebula(vec3 p){
    float n=.56*ctValueNoise(p)+.28*ctValueNoise(p*2.08+7.0);
    if(VoidQuality>=2)n+=.11*ctValueNoise(p*4.13-3.0);
    if(VoidQuality>=3)n+=.05*ctValueNoise(p*8.21+11.0);
    return n;
}
float gauss(float x){return exp(-x*x);}
vec3 stars(vec3 d,float density,float chance,float t,float layer){
    vec3 p=d*density+vec3(VoidSeed*1.1,VoidSeed*.7,layer*19.7);
    vec3 cell=floor(p),f=fract(p);
    vec3 h=hash33(cell+layer);
    float aa=clamp(length(fwidth(p))*.48,.014,.095);
    if(h.x>chance)return vec3(0);
    vec3 delta=f-(.24+.52*h);
    float dist=length(delta);
    float radius=.052+.065*h.y;
    float point=1.0-smoothstep(radius,radius+aa,dist);
    float soft=gauss(dist/(radius*1.9))*.23;
    float twinkle=.82+.18*sin(t*(.6+h.z)+h.y*71.0);
    vec3 c=mix(vec3(.48,.65,1.0),vec3(.98,.96,1.0),h.z);
    return c*(point+soft)*twinkle*(.35+.65*h.y);
}
void main(){
    float t=GameTime*2400.0;
    vec3 color;
    float alpha=tint.a*ColorModulator.a;
    if(uv.x<1.5){
        vec3 d=normalize(ray);
        float angularRadius=length(VoidFocus);
        vec3 focus=angularRadius>.001 ? VoidFocus/angularRadius : vec3(0,0,1);
        float facing=dot(d,focus);
        vec3 tangent=d-focus*facing;
        float separation=length(tangent);
        // Deflect only the procedural background rays, not the Minecraft framebuffer.
        // Warp the star field into arcs surrounding the world-anchored black core.
        vec3 warped=d;
        if(facing>0.0 && angularRadius>.001){
            float delta=separation-angularRadius;
            float bend=.15*angularRadius*gauss(delta/max(.04,angularRadius*.65));
            vec3 away=tangent/max(.001,separation);
            warped=normalize(d+away*bend-focus*bend*separation*.4);
        }
        vec3 axis=normalize(vec3(.17,.91,.38));
        float band=gauss(dot(warped,axis)*3.2);
        float n=nebula(warped*5.5+vec3(VoidSeed,.0,t*.007));
        float dust=pow(max(0.0,n-.19),2.0)*band;
        color=vec3(.002,.003,.008)+dust*vec3(.12,.17,.28);
        color+=stars(warped,25.0,.16,t,1.0)*.94;
        if(VoidQuality>=2)color+=stars(warped,49.0,.15,t,2.0)*.76;
        if(VoidQuality>=3)color+=stars(warped,73.0,.13,t,3.0)*.56;
        // White information streams across the entire dome, tied to the focus rather than the view.
        if(angularRadius>.001){
            vec3 right=cross(vec3(0,1,0),focus);
            right=length(right)>.01 ? normalize(right) : vec3(1,0,0);
            vec3 up=normalize(cross(focus,right));
            float x=dot(d,right), y=dot(d,up);
            float streak=0.0;
            int count=VoidQuality>=3 ? 9 : VoidQuality>=2 ? 7 : 4;
            for(int i=0;i<9;i++){
                if(i>=count)break;
                float fi=float(i);
                float lane=(fi-float(count-1)*.5)*.045;
                float curve=lane+.021*sin(x*5.0+fi*1.72-t*.35)+.013*sin(x*13.0-fi);
                float line=gauss((y-curve)*(105.0+fi*5.0));
                float motion=pow(clamp(.5+.5*cos(x*18.0-fi*2.7-t*1.75),0.0,1.0),5.0);
                streak+=line*(.09+.36*motion);
            }
            float side=smoothstep(.03,.24,abs(x));
            float forwardMask=smoothstep(-.4,.45,facing);
            color+=vec3(.65,.78,1.0)*streak*side*forwardMask*.46;
            float halo=gauss((separation-angularRadius*1.08)/max(.025,angularRadius*.38))*smoothstep(.15,.7,facing);
            color+=vec3(.045,.065,.13)*halo;
        }
        // Opening pulse is a brief, smooth reveal rather than a full-screen flash.
        float opening=gauss((VoidAge-11.0)*.16);
        color+=vec3(.045,.065,.12)*opening;
    }else{
        vec2 p=vec2(uv.x-2.0,uv.y)*2.0-1.0;
        float r=length(p);
        if(r>=1.0 || r<.306)discard;
        float a=atan(p.y,p.x);
        float rim=.347+.011*sin(a*7.0-t*1.4);
        float core=gauss((r-rim)*47.0);
        float corona=gauss((r-rim)*15.0);
        float turbulence=.53+.47*sin(a*5.0+r*48.0-t*2.6+sin(a*9.0+t*.7));
        float lace=gauss((r-.415-.035*sin(a*4.0-t*1.2))*28.0)*pow(max(0.0,turbulence),3.0);
        float outer=gauss((r-.54)*10.0)*pow(clamp(.5+.5*cos(a*3.0-r*22.0+t*2.1),0.0,1.0),6.0);
        // Multiple white and icy light ribbons reach well beyond the event horizon.
        float sheet=0.0;
        for(int i=0;i<7;i++){
            float fi=float(i), x=abs(p.x);
            float lane=(fi-3.0)*.038;
            float curve=lane+.033*sin(p.x*9.0+fi*1.71-t*.9)+.017*sin(p.x*21.0-fi);
            float line=gauss((p.y-curve)*(48.0+fi*4.0));
            float streak=.48+.52*pow(clamp(.5+.5*cos(x*22.0-t*2.1+fi),0.0,1.0),4.0);
            sheet+=line*streak*(i==3 ? .94 : .38)*smoothstep(.30,.39,x)*(1.0-smoothstep(.69,.99,x));
        }
        float mist=gauss((r-.38)*7.0)*.21;
        float opening=gauss((VoidAge-13.0)*.13);
        color=mix(vec3(.39,.58,.96),vec3(1.0,.985,1.0),clamp(core+sheet*.94,0.0,1.0));
        color+=vec3(.23,.18,.33)*lace;
        alpha*=clamp(core+corona*.65+lace*.58+outer*.33+sheet*.93+mist+opening*.13*corona,0.0,1.0);
        alpha*=1.0-smoothstep(.94,1.0,r);
    }
    if(alpha<.006)discard;
    fragColor=vec4(clamp(color*ColorModulator.rgb,0.0,1.0),alpha);
}
