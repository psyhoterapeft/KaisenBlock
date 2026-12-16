#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 ShrineCenter;
out vec2 uv;
out vec4 tint;
out vec3 ray;
const float PI=3.14159265359;
void main(){
    gl_Position=ProjMat*ModelViewMat*vec4(Position,1.0);
    uv=UV0;
    tint=Color;
    float a=PI*(UV0.y-.5), b=2.0*PI*UV0.x;
    ray=ShrineCenter+vec3(cos(a)*cos(b),sin(a),cos(a)*sin(b));
}
