#version 330

uniform sampler2D GlowSampler;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec3 glow = texture(GlowSampler, texCoord).rgb;
    fragColor = vec4(glow * 0.45, 1.0);
}
