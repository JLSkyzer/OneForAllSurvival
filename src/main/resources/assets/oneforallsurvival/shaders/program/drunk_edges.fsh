#version 150

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

uniform float Radius;

out vec4 fragColor;

// Net au centre, trouble sur les bords.
void main() {
    float amount = smoothstep(0.18, 0.62, distance(texCoord, vec2(0.5)));
    vec4 sum = texture(DiffuseSampler, texCoord);
    float weight = 1.0;
    for (int ring = 1; ring <= 2; ring++) {
        for (int i = 0; i < 8; i++) {
            float angle = float(i) * 0.7853982 + float(ring) * 0.39;
            vec2 offset = vec2(cos(angle), sin(angle)) * oneTexel * Radius * amount * float(ring) * 0.5;
            sum += texture(DiffuseSampler, texCoord + offset);
            weight += 1.0;
        }
    }
    fragColor = vec4((sum / weight).rgb, 1.0);
}
