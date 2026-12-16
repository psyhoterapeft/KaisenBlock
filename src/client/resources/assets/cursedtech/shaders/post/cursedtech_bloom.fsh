#version 150

uniform sampler2D Source;
uniform sampler2D Baseline;
uniform int BloomMode;
uniform vec2 Step;
uniform float Strength;

in vec2 uv;
out vec4 color;

void main() {
    vec3 center = texture(Source, uv).rgb;
    if (BloomMode == 0) {
        vec3 added = max(center - texture(Baseline, uv).rgb, vec3(0.0));
        float peak = max(center.r, max(center.g, center.b));
        float increase = max(added.r, max(added.g, added.b));
        color = vec4(added * smoothstep(0.38, 0.78, peak) * smoothstep(0.04, 0.30, increase), 1.0);
    } else if (BloomMode == 1) {
        // Bilinear taps approximate a nine-sample Gaussian in one direction.
        vec3 blur = center * 0.227027;
        blur += (texture(Source, uv + Step * 1.384615).rgb
               + texture(Source, uv - Step * 1.384615).rgb) * 0.316216;
        blur += (texture(Source, uv + Step * 3.230769).rgb
               + texture(Source, uv - Step * 3.230769).rgb) * 0.070270;
        color = vec4(blur, 1.0);
    } else if (BloomMode == 2) {
        color = vec4(center * Strength, 0.0);
    } else {
        // SDR resolve: keep in-range scene colors exactly; compress over-range RGB
        // together to preserve hue. Bloom uses the uncompressed floating-point input.
        vec4 hdr = texture(Source, uv);
        float peak = max(1.0, max(hdr.r, max(hdr.g, hdr.b)));
        color = vec4(max(hdr.rgb, vec3(0.0)) / peak, clamp(hdr.a, 0.0, 1.0));
    }
}
