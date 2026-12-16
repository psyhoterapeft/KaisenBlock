#version 150
uniform mat4 View;
uniform mat4 Projection;
// Four arrays of 24 vec4s fit the GL 3.2 vertex uniform component minimum, including View/Projection.
uniform int BatchCount;
uniform vec4 Origins[24];    // xyz in camera space, scale
uniform vec4 Directions[24]; // xyz and age
uniform vec4 Tints[24];      // rgb and life
uniform ivec4 Ranges[24];    // [first,end), seed and profile (0 ember, 1 burst, 2 wake)
out vec2 uv;
out vec4 particleColor;
uint hash(uint x){x^=x>>16u;x*=0x7feb352du;x^=x>>15u;x*=0x846ca68bu;x^=x>>16u;return x;}
float rnd(uint x){return float(hash(x)&0x00ffffffu)/16777216.0;}
void main(){
    // Find the span containing this instance in at most five probes. Preserve the old local seed.
    int lo=0, hi=BatchCount-1;
    for(int i=0;i<5 && lo<hi;i++){
        int mid=(lo+hi)/2;
        if(gl_InstanceID<Ranges[mid].y) hi=mid;
        else lo=mid+1;
    }
    ivec4 span=Ranges[lo];
    int Profile=span.w;
    vec3 Origin=Origins[lo].xyz, Direction=Directions[lo].xyz, Tint=Tints[lo].rgb;
    uint id=uint(gl_InstanceID-span.x)*17u+uint(span.z);
    float a=rnd(id+1u)*6.2831853;
    float y=rnd(id+2u)*2.0-1.0;
    vec3 radial=vec3(cos(a)*sqrt(max(0.0,1.0-y*y)),y,sin(a)*sqrt(max(0.0,1.0-y*y)));
    float speed=.35+.65*rnd(id+3u);
    float scale=Origins[lo].w;
    float age=Directions[lo].w;
    float life=Tints[lo].w*(.5+.5*rnd(id+4u));
    float t=clamp(age/life,0.0,1.0);
    float alpha=0.0;
    vec3 offset;
    vec3 color=Tint;
    float size=scale*(.025+.055*rnd(id+5u));
    if(Profile==2){
        float phase=fract(age/(12.0+12.0*rnd(id+6u))+rnd(id+7u));
        vec3 axis=normalize(Direction+vec3(0,0,.0001));
        vec3 side=normalize(cross(axis,abs(axis.y)>.9?vec3(1,0,0):vec3(0,1,0)));
        vec3 up=cross(axis,side);
        float spin=a+phase*5.0+age*.07;
        offset=-axis*scale*phase*6.2+(side*cos(spin)+up*sin(spin))*scale*(.22+.65*phase)*speed;
        alpha=sin(phase*3.14159265)*(.40+.55*rnd(id+8u))*smoothstep(0.0,3.0,age);
        color=mix(Tint,vec3(1),.18*rnd(id+9u));
        size*=.8+phase*.6;
    }else{
        float travel=1.0-exp(-t*3.0);
        offset=radial*scale*travel*speed*(Profile==0?3.5:2.9);
        if(Profile==0){
            offset.y+=scale*(t*2.7-t*t*.65);
            color=mix(vec3(1.0,.22,.025),vec3(1.0,.91,.48),(1.0-t)*rnd(id+8u));
        }else{
            offset.y-=scale*.75*t*t;
            color=mix(Tint,vec3(1),.35*rnd(id+9u)*(1-t));
        }
        alpha=smoothstep(0.0,.04,t)*(1.0-smoothstep(.35,1.0,t))*(.5+.5*rnd(id+10u));
        size*=1.0-.45*t;
    }
    vec2 corner=vec2((gl_VertexID&1)==0?-1:1,(gl_VertexID&2)==0?-1:1);
    uv=corner;
    vec4 center=View*vec4(Origin+offset,1);
    center.xy+=corner*size*vec2(Profile==0?.62:1.0,Profile==0?1.65:1.0);
    gl_Position=Projection*center;
    particleColor=vec4(color,alpha);
}
