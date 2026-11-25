#version 330

layout(std140) uniform SkillFrame {
    vec4 FrameInfo;
};

#if !defined(SKILL_EMISSION) && !defined(SKILL_FLAT)
uniform sampler2D SceneSampler;
#endif

in vec2 skillUv;
in vec4 skillColor;
out vec4 fragColor;

void main() {
    float time = FrameInfo.x;
    float mask;
    vec2 warp;
    if (skillUv.y > 1.5) {
        vec2 p = skillUv - vec2(3.0);
        float radius = length(p);
        float angle = radius > 0.001 ? atan(p.y, p.x) : 0.0;
        float ring = 1.0 - smoothstep(0.018, 0.075, abs(radius - 0.86));
        float innerRing = 0.55 * (1.0 - smoothstep(0.014, 0.045, abs(radius - 0.59)));
        float spokes = pow(max(0.0, cos(angle * 8.0 + time * 0.65)), 28.0);
        float glyphs = spokes * smoothstep(0.65, 0.72, radius) * (1.0 - smoothstep(0.82, 0.88, radius));
        float fill = (1.0 - smoothstep(0.73, 0.98, radius)) * 0.07;
        mask = clamp(ring + innerRing + glyphs + fill, 0.0, 1.0);
        warp = p / max(radius, 0.001) * sin(radius * 23.0 - time * 5.0);
    } else {
        float edge = sin(clamp(skillUv.y, 0.0, 1.0) * 3.14159265);
        float streak = 0.65 + 0.35 * sin(skillUv.x * 24.0 - time * 15.0);
        mask = pow(max(edge, 0.0), 0.65) * streak;
        warp = vec2(sin(skillUv.x * 15.0 + time * 7.0), cos(skillUv.y * 12.0 - time * 6.0));
    }
    float alpha = clamp(skillColor.a * mask, 0.0, 0.85);
    if (alpha < 0.008) discard;
#ifdef SKILL_EMISSION
    // The emission target uses ONE + ONE blending. Its radiance must follow the
    // same coverage and lifetime as the translucent surface before the bloom blur.
    fragColor = vec4(skillColor.rgb * alpha * (0.30 + mask * 0.50), alpha);
#elif defined(SKILL_FLAT)
    fragColor = vec4(skillColor.rgb, alpha);
#else
    // Sample a copy, never the framebuffer being written; this is local scene refraction.
    vec2 screenUv = gl_FragCoord.xy * FrameInfo.yz;
    vec2 offset = warp * FrameInfo.yz * 3.0 * FrameInfo.w * alpha;
    vec3 scene = texture(SceneSampler, clamp(screenUv + offset, vec2(0.001), vec2(0.999))).rgb;
    vec3 tinted = mix(skillColor.rgb, scene + skillColor.rgb * 0.18, 0.22 * FrameInfo.w);
    fragColor = vec4(tinted, alpha);
#endif
}
