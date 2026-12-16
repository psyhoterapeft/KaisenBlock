#version 150
in vec2 uv;
in vec4 tint;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform int CursedSamples;
out vec4 fragColor;
uniform float HdrEmission;
vec3 ctEmission(vec3 rgb, float alpha, float boost) {
    rgb = clamp(rgb,0.0,1.0);
    float peak = max(rgb.r,max(rgb.g,rgb.b));
    return rgb * (1.0 + HdrEmission * boost * smoothstep(.5,.95,peak) * smoothstep(.12,.75,alpha));
}

float gaussian(float x) { return exp(-x*x); }
float waves(vec3 p, float t) {
    float a = sin(6.7*p.x + 5.2*p.y - 4.1*p.z + 1.8*t);
    float b = sin(9.1*p.y - 7.3*p.z + 3.4*p.x - 2.4*t);
    float c = sin(12.0*p.z + 6.3*p.x + 3.8*p.y + 1.1*t);
    return .5 + .5*sin(a*1.6 + b*1.3 + c*.9);
}
vec3 plasma(vec3 p, float t, vec3 base) {
    float flow = waves(p,t);
    float filaments = pow(max(0.0,1.0-abs(2.0*flow-1.0)),9.0);
    vec3 hot = mix(base,vec3(1.0,.90,1.0),.78);
    return base * (.30 + .55*flow) + hot * filaments * .95;
}
// Blue: an inward winding, cool singularity. Red: a compact, hot repulsive nucleus.
// These use only analytic surface shading, not Purple's volumetric sampling loop.
vec4 lesserTechnique(vec2 p, float r, float angle, float t, int mode, vec3 base) {
    bool blue = mode == 2 || mode == 3;
    bool shock = mode == 3 || mode == 5;
    vec3 col = base;
    float alpha = 0.0;
    if (shock) {
        float ripple = sin(angle*(blue ? 5.0 : 9.0) + t*(blue ? -3.0 : 5.0))*.014;
        float ring = gaussian((r-.78-ripple)*(blue ? 22.0 : 36.0));
        float haze = gaussian((r-.78)*12.0);
        col = mix(base,blue ? vec3(.58,.81,1.0) : vec3(1.0,.62,.56),ring*.58);
        alpha = (ring*(blue ? .45 : .69) + haze*.09)*(1.0-smoothstep(.88,1.0,r));
    } else {
        float coreRadius = blue ? .56 : .60;
        float q = r/coreRadius;
        float halo = exp(-r*r*(blue ? 5.8 : 7.5))*(1.0-smoothstep(.72,1.0,r));
        alpha = halo*(blue ? .20 : .23);
        if (q < 1.0) {
            float depth = sqrt(max(0.0,1.0-q*q));
            float rim = gaussian((q-.87)*8.0);
            float edge = 1.0-smoothstep(.92,1.0,q);
            if (blue) {
                // A phase moving toward smaller r, with a tighter twist near the dark center.
                float spiral = pow(clamp(.5+.5*cos(angle*3.0 + q*13.0 + t*2.7),0.0,1.0),7.0);
                float voidCore = exp(-q*q*13.0);
                col = mix(base*.64,vec3(.018,.075,.22),voidCore*.90);
                col += vec3(.19,.42,.68)*spiral*(1.0-voidCore)*.72;
                col += vec3(.24,.44,.60)*rim*.61;
                alpha = max(alpha,(.44+.36*depth)*edge);
            } else {
                float pressure = pow(clamp(.5+.5*cos(q*19.0-t*4.0+sin(angle*6.0)*.7),0.0,1.0),8.0);
                float nucleus = exp(-q*q*6.5);
                col = mix(base*.82,vec3(1.0,.61,.52),nucleus*.73);
                col += vec3(.21,.055,.048)*pressure;
                col += vec3(.27,.12,.10)*rim;
                alpha = max(alpha,(.48+.38*depth)*edge);
            }
        }
        if (blue) {
            float funnel = pow(clamp(.5+.5*cos(angle*2.0+r*15.0+t*2.7),0.0,1.0),11.0);
            alpha = max(alpha,funnel*gaussian((r-.68)*8.0)*.14);
        }
    }
    return vec4(clamp(col,0.0,1.0),clamp(alpha,0.0,1.0));
}

void main() {
    int mode = int(floor((uv.x+.01)/2.0));
    bool shock = mode == 1;
    vec2 p = (vec2(uv.x - float(mode*2),uv.y) * 2.0 - 1.0);
    float r = length(p);
    if (r >= 1.0) discard;
    float t = GameTime * 2400.0;
    float angle = r < 0.0001 ? 0.0 : atan(p.y,p.x);
    vec3 base = tint.rgb;
    if (mode >= 2) {
        vec4 lesser = lesserTechnique(p,r,angle,t,mode,base);
        lesser.a *= tint.a*ColorModulator.a;
        if (lesser.a < .008) discard;
        fragColor = vec4(ctEmission(lesser.rgb*ColorModulator.rgb,lesser.a,1.15),lesser.a);
        return;
    }
    float alpha;
    vec3 col;
    if (shock) {
        float ripple = sin(angle*8.0 + t*7.0)*.025 + sin(angle*13.0-t*4.0)*.012;
        float ring = gaussian((r-.78-ripple)*27.0);
        float haze = gaussian((r-.76)*9.0);
        float inner = gaussian((r-.60-ripple)*40.0)*.4;
        alpha = (ring*.88 + haze*.19 + inner*.4) * (1.0-smoothstep(.90,1.0,r));
        col = mix(base,vec3(.98,.85,1.0),clamp(ring,0.0,1.0));
    } else {
        // Integrate an emissive procedural volume through an analytic sphere.
        vec2 q = p / .54;
        float rr = dot(q,q);
        float halo = exp(-r*r*5.7) * (1.0-smoothstep(.72,1.0,r));
        float filament = pow(.5+.5*sin(angle*5.0 + r*22.0 - t*3.0),12.0);
        col = base * .9;
        alpha = halo*(.26 + .20*filament);
        if (rr < 1.0) {
            float depth = sqrt(1.0-rr);
            int steps = clamp(CursedSamples, 4, 20);
            vec3 sum = vec3(0.0);
            float density = 0.0;
            for (int i=0;i<20;i++) {
                if (i>=steps) break;
                float z = mix(-depth,depth,(float(i)+.5)/float(steps));
                vec3 pos=vec3(q,z);
                float d=(.25+.75*waves(pos,t))*(1.0-.45*length(pos));
                sum += plasma(pos,t,base)*d;
                density += d;
            }
            vec3 emissive = sum/max(density,.001);
            float limb = pow(1.0-depth,2.0);
            float nucleus = exp(-rr*9.0);
            col = mix(emissive, vec3(.09,.015,.17), nucleus*.70);
            col += mix(base,vec3(.95,.83,1.0),.8)*limb*.88;
            col += vec3(.45,.22,.85)*pow(max(0.0,waves(vec3(q,depth),t)),10.0)*.55;
            alpha = max(alpha, .52+.42*depth);
            alpha = max(alpha, limb*.90);
        }
        float arc=gaussian((r-.58-.025*sin(4.0*angle-t*2.0))*23.0)*filament;
        col = mix(col,vec3(.95,.73,1.0),clamp(arc*.82,0.0,1.0));
        alpha = max(alpha,arc*.58);
    }
    alpha = clamp(alpha*tint.a*ColorModulator.a,0.0,1.0);
    if (alpha < .008) discard;
    fragColor=vec4(ctEmission(col*ColorModulator.rgb,alpha,1.7),alpha);
}
