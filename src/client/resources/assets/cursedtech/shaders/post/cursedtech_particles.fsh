#version 150
uniform float Emission;
in vec2 uv;
in vec4 particleColor;
out vec4 fragColor;
void main(){
    float r=dot(uv,uv);
    if(r>=1.0||particleColor.a<.004)discard;
    float core=exp(-r*8.0),halo=exp(-r*2.8)*(1.0-smoothstep(.6,1.0,r));
    float alpha=particleColor.a*(core*.86+halo*.35);
    vec3 rgb=mix(particleColor.rgb,vec3(1),core*.25)*(1.0+Emission*core*1.35);
    fragColor=vec4(rgb,alpha);
}
