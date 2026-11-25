#version 330

uniform sampler2D GlowSampler;
layout(std140) uniform BloomDirection {
    vec4 BlurInfo;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 stepUv = BlurInfo.xy;
    vec3 color = texture(GlowSampler, texCoord).rgb * 0.227027;
    color += texture(GlowSampler, texCoord + stepUv * 1.384615).rgb * 0.316216;
    color += texture(GlowSampler, texCoord - stepUv * 1.384615).rgb * 0.316216;
    color += texture(GlowSampler, texCoord + stepUv * 3.230769).rgb * 0.070270;
    color += texture(GlowSampler, texCoord - stepUv * 3.230769).rgb * 0.070270;
    fragColor = vec4(color, 1.0);
}
