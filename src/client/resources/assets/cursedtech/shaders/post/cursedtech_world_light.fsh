#version 150
uniform sampler2D Scene;
uniform sampler2D Depth;
uniform mat4 InverseViewProjection;
uniform int Count;
uniform vec4 Lights[12];
uniform vec4 Colors[12];
uniform int WarpCount;
uniform vec4 Warps[12]; // camera-relative center, radius
uniform vec4 WarpParams[12]; // projected UV, profile, strength
uniform float WarpTime;
uniform int VolumeCount;
uniform int VolumeSteps;
uniform vec4 Volumes[6]; // center and horizontal radius
uniform vec4 VolumeColors[6]; // tint and density
uniform vec4 VolumeParams[6]; // smoke flag, normalized age, heat, vertical aspect
in vec2 uv;
out vec4 fragColor;

vec3 reconstruct(vec2 coord, float depth) {
    vec4 p = InverseViewProjection * vec4(coord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// Explicit bilinear read: vanilla color attachment is normally nearest filtered.
vec3 sceneBilinear(vec2 coord, ivec2 size) {
    vec2 p = clamp(coord * vec2(size) - .5, vec2(0), vec2(size-1));
    ivec2 a = ivec2(floor(p)), b = min(a+ivec2(1),size-1);
    vec2 f = fract(p);
    return mix(mix(texelFetch(Scene,a,0).rgb,texelFetch(Scene,ivec2(b.x,a.y),0).rgb,f.x),
               mix(texelFetch(Scene,ivec2(a.x,b.y),0).rgb,texelFetch(Scene,b,0).rgb,f.x),f.y);
}

vec3 warpedScene(vec3 base, vec3 pos, float depth, ivec2 size) {
    if(WarpCount==0) return base;
    float aspect=float(size.x)/float(size.y);
    vec2 metric=vec2(aspect,1.0);
    vec3 ray=normalize(pos);
    float surfaceDistance=depth>=.999999 ? 1e6 : length(pos);
    vec2 displacement=vec2(0);
    float front=1e6;
    for(int i=0;i<WarpCount;i++) {
        vec3 center=Warps[i].xyz;
        float radius=Warps[i].w;
        float along=dot(center,ray);
        if(along<=.1) continue;
        float dist=length(center-ray*along);
        float q=dist/radius;
        if(q>=1.0) continue;
        float entry=max(.1,along-sqrt(max(0.0,radius*radius-dist*dist)));
        if(surfaceDistance<entry-.05) continue;
        float occlusion=smoothstep(entry-.05,entry+max(.2,radius*.14),surfaceDistance);
        vec2 radial=(uv-WarpParams[i].xy)*metric;
        float radialLen=length(radial);
        vec2 axis=radial/max(radialLen,.001);
        vec2 tangent=vec2(-axis.y,axis.x);
        float mask=smoothstep(.10,.30,q)*(1.0-smoothstep(.65,1.0,q))*occlusion;
        float angular=clamp(radius/max(along,.4),.0,.48);
        float strength=WarpParams[i].w * mask * min(.062,angular*.13);
        float mode=WarpParams[i].z;
        vec2 shift;
        if(mode<.5) { // Purple: spatial lens with a rotating shear.
            shift=axis*.95+tangent*.42*sin(q*10.0-WarpTime*4.0);
        } else if(mode<1.5) { // Blue: inward vortex.
            shift=-axis*.72+tangent*.68;
        } else if(mode<2.5) { // World Slash: fractured pressure wave along the cut.
            shift=axis*(.7+.3*sin(q*23.0-WarpTime*8.0))+tangent*.48;
        } else { // Fuga: rising, animated heat haze.
            shift=vec2(sin(uv.y*107.0+WarpTime*9.0+q*7.0),.34*cos(uv.x*87.0-WarpTime*5.0))*.78;
        }
        displacement+=shift*strength;
        front=min(front,entry);
    }
    float amount=length(displacement);
    if(amount<.00005) return base;
    displacement*=min(1.0,.055/amount);
    // Fade at the viewport boundary; never sample outside the scene.
    vec2 edge=min(uv,1.0-uv);
    displacement*=smoothstep(0.0,.025,min(edge.x,edge.y));
    vec2 sampleUv=clamp(uv+displacement/metric,vec2(0),vec2(1));
    ivec2 sp=clamp(ivec2(sampleUv*vec2(size)),ivec2(0),size-1);
    float shiftedDepth=texelFetch(Depth,sp,0).r;
    float shiftedDistance=shiftedDepth>=.999999?1e6:length(reconstruct(sampleUv,shiftedDepth));
    // Do not drag a foreground silhouette across a background lens.
    float accept=smoothstep(front-.05,front+.18,shiftedDistance);
    return mix(base,sceneBilinear(sampleUv,size),accept);
}

// Integrate only the visible ray interval through each local ellipsoid.
vec3 volumeScene(vec3 base, vec3 pos, float depth) {
    if(VolumeCount==0) return base;
    vec3 ray=normalize(pos);
    float surfaceDistance=depth>=.999999 ? 1e6 : length(pos);
    float optical=0.0;
    vec3 smokeTint=vec3(0);
    vec3 emission=vec3(0);
    for(int i=0;i<VolumeCount;i++) {
        float radius=Volumes[i].w;
        vec4 params=VolumeParams[i];
        vec3 stretch=vec3(1.0,1.0/max(.3,params.w),1.0)/radius;
        vec3 origin=-Volumes[i].xyz*stretch, dir=ray*stretch;
        float a=dot(dir,dir), b=dot(origin,dir);
        float c=dot(origin,origin)-1.0;
        float disc=b*b-a*c;
        if(disc<=0.0) continue;
        float root=sqrt(disc);
        float enter=max(.06,(-b-root)/a);
        float leave=min(surfaceDistance,(-b+root)/a);
        if(leave<=enter) continue;
        float stepSize=(leave-enter)/float(VolumeSteps);
        float normalizedStep=stepSize/radius;
        float localOptical=0.0;
        float localGlow=0.0;
        for(int j=0;j<6;j++) {
            if(j>=VolumeSteps) break;
            vec3 q=origin+dir*(enter+(float(j)+.5)*stepSize);
            float r2=dot(q,q);
            float envelope=max(0.0,1.0-r2);
            float density=envelope*envelope;
            if(params.x>.5) {
                // Three-dimensional, continuous turbulent billows, advected upward as they cool.
                vec3 flow=q*vec3(5.2,4.0,5.2)+vec3(0,-params.y*5.2,0);
                float billow=.5+.5*sin(flow.x+sin(flow.y*1.35)+flow.z*1.1)
                                      *cos(flow.z-sin(flow.y*.9)+flow.x*.65);
                float detail=.5+.5*sin(flow.x*2.7-flow.z*2.3+sin(flow.y*2.1));
                density*=.24+1.15*smoothstep(.15,.80,billow*.75+detail*.25);
                localOptical+=density*normalizedStep*VolumeColors[i].a*1.7;
                localGlow+=density*envelope*normalizedStep*VolumeColors[i].a*params.z;
            } else {
                // Soft volumetric scatter around energy, not an opaque sprite.
                localGlow+=density*normalizedStep*VolumeColors[i].a;
            }
        }
        if(params.x>.5) {
            optical+=localOptical;
            smokeTint+=VolumeColors[i].rgb*localOptical;
            emission+=vec3(1.0,.36,.065)*localGlow*.65;
        } else {
            emission+=VolumeColors[i].rgb*localGlow*.95;
        }
    }
    float transmittance=exp(-min(optical,5.0));
    vec3 fog=smokeTint/max(optical,.0001);
    vec3 surface=mix(fog,base,transmittance);
    vec3 glow=1.0-exp(-emission*(.55+.45*transmittance));
    return clamp(surface+(1.0-surface)*glow,0.0,1.0);
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 size = textureSize(Scene,0);
    vec4 base = texelFetch(Scene, pixel, 0);
    float depth = texelFetch(Depth, pixel, 0).r;
    vec3 pos = reconstruct(uv, min(depth, 0.999999));
    vec3 dx = dFdx(pos), dy = dFdy(pos);
    base.rgb = warpedScene(base.rgb,pos,depth,size);
    if (depth >= 0.999999 || Count==0) { fragColor = vec4(volumeScene(base.rgb,pos,depth),base.a); return; }
    vec3 n = cross(dx, dy);
    float nl = length(n);
    n = nl > 0.00001 ? n / nl : vec3(0.0, 1.0, 0.0);
    if (dot(n, -pos) < 0.0) n = -n;
    vec3 light = vec3(0.0);
    for (int i=0; i<Count; ++i) {
        vec3 delta = Lights[i].xyz - pos;
        float radius = Lights[i].w;
        float dist = length(delta);
        if (dist >= radius) continue;
        float falloff = 1.0 - dist/radius;
        float facing = max(dot(n, delta/max(dist,0.001)), 0.0);
        light += Colors[i].rgb * Colors[i].a * falloff * falloff * (0.25 + 0.75*facing);
    }
    vec3 gain = 1.0 - exp(-light);
    vec3 surface = base.rgb + (1.0-base.rgb)*gain*(0.24+0.76*sqrt(base.rgb));
    fragColor = vec4(volumeScene(surface,pos,depth),base.a);
}
