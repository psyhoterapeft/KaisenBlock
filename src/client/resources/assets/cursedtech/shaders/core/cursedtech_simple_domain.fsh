#version 150

uniform vec4 ColorModulator;
uniform int SimpleDomainQuality;
in vec2 uv;
// R: lifetime progress; G: ripple progress (1 = idle); B: grazing angle; A: visibility.
in vec4 shellData;
out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;

float band(float distanceToCore, float width) {
    float pixel = clamp(fwidth(distanceToCore), 0.001, 0.045);
    return 1.0 - smoothstep(width, width + pixel, distanceToCore);
}

void main() {
    float time = shellData.r;
    float theta = uv.x * TAU;
    float height = sin((uv.y - 0.5) * PI);
    float latitude = abs(height);
    float rim = pow(clamp(shellData.b, 0.0, 1.0), 2.2);

    float edge = band(latitude, 0.007);
    float halo = 1.0 - smoothstep(0.006, 0.047, latitude);
    float trace = band(abs(latitude - 0.071 - 0.013 * sin(theta * 12.0 - time * TAU)), 0.006);
    trace *= 0.3 + 0.7 * pow(0.5 + 0.5 * sin(theta * 8.0 + time * TAU), 2.0);
    float filament = 0.0;
    if (SimpleDomainQuality >= 2) {
        float drift = theta * 9.0 + 3.9 * height + 0.35 * sin(height * 10.0 - time * TAU);
        float tip = 1.0 - smoothstep(0.74, 0.98, latitude);
        filament = band(abs(sin(drift)), 0.026) * tip * (0.32 + 0.68 * rim);
    }
    if (SimpleDomainQuality >= 3) {
        float crossing = theta * 13.0 - height * 7.5 + time * TAU;
        filament += 0.35 * band(abs(sin(crossing)), 0.021) * rim * (1.0 - latitude);
    }

    float rippleHeight = mix(0.06, 0.94, shellData.g);
    float rippleDistance = abs(latitude - rippleHeight);
    float ripple = (0.75 * band(rippleDistance, 0.021)
        + 0.25 * (1.0 - smoothstep(0.024, 0.10, rippleDistance))) * (1.0 - shellData.g);

    float alpha = 0.012 + 0.16 * rim + 0.12 * halo + 0.36 * edge
        + 0.10 * trace + 0.048 * filament + 0.46 * ripple;
    float core = clamp(edge * 0.85 + halo * 0.18 + trace * 0.45 + ripple, 0.0, 1.0);
    vec3 color = mix(vec3(0.41, 0.73, 0.98), vec3(0.94, 0.99, 1.0), core);
    fragColor = vec4(color, min(0.54, alpha) * shellData.a) * ColorModulator;
}
