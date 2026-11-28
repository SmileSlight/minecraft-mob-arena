#version 330

layout(std140) uniform SkillFrame {
    vec4 FrameInfo;
};

#if !defined(SKILL_EMISSION) && !defined(SKILL_FLAT)
uniform sampler2D SceneSampler;
#endif
uniform sampler2D HoneycombSampler;

in vec2 skillUv;
in vec4 skillColor;
out vec4 fragColor;

void main() {
    float time = FrameInfo.x;
    float mask;
    vec2 warp;
    float emission = 1.0;
    float refraction = 1.0;
    vec3 tint = skillColor.rgb;
    if (skillUv.y >= 31.5) {
        bool warning = skillUv.y >= 33.5;
        vec2 p = (skillUv - vec2(0.0,warning ? 34.0 : 32.0)) * 2.0 - 1.0;
        float dist = length(p), progress = skillColor.r;
        if (dist > 1.0) discard;
        float border = smoothstep(.975,.985,dist) * (1.0-smoothstep(.991,1.0,dist));
        float wave = smoothstep(progress-.28,progress-.04,dist) * (1.0-smoothstep(progress,progress+.05,dist));
        float hex = texture(HoneycombSampler,p*vec2(3.0,5.196152)).r;
        float leading = 1.0-smoothstep(.006,.021,abs(dist-min(1.0,progress*4.0)));
        mask = warning ? border * .6 : border*.86 + wave*hex*.87 + leading*.24;
        tint = mix(vec3(1.0,.82,.29),vec3(.61,1.0,.64),.22*wave);
        emission = 1.25; refraction = 0.0; warp = vec2(0.0);
    } else if (skillUv.y >= 17.5) {
        // V is physical distance along each gilded blade. The shimmer runs root to tip.
        float v = skillUv.y-18.0;
        float filament = .5 + .5*cos(6.283185*(v*3.0-time*4.2));
        mask = .62 + .38*filament;
        emission = 1.42; refraction = 0.0; warp = vec2(0.0);
    } else if (skillUv.y >= 7.5) {
        // Native faces carry a material tag outside the legacy ribbon/decal UV ranges.
        float material = floor((skillUv.y - 8.0 + 0.001) / 2.0);
        vec2 uv = vec2(skillUv.x, skillUv.y - (8.0 + material * 2.0));
        float grain = sin(uv.x * 17.0 + time * 1.7) * cos(uv.y * 19.0 - time * 2.3);
        warp = vec2(sin(uv.x * 12.0 + time * 3.0), cos(uv.y * 13.0 - time * 2.0));
        mask = 1.0;
        if (material < 0.5) {
            emission = 0.06;
            refraction = 0.0;
        } else if (material < 1.5) {
            mask = 0.88 + 0.12 * grain;
            emission = 0.22;
            refraction = 1.3;
        } else if (material < 2.5) {
            mask = 0.78 + 0.22 * sin(uv.y * 18.0 - time * 6.0);
            emission = 1.15;
            refraction = 0.3;
        } else if (material < 3.5) {
            vec2 p = uv * 2.0 - 1.0;
            mask = (1.0 - smoothstep(0.35, 1.35, length(p))) * (0.7 + 0.3 * grain);
            emission = 0.04;
            refraction = 0.18;
        } else {
            mask = 0.8 + 0.2 * sin(time * 2.5 + uv.x * 3.0);
            emission = 0.9;
            refraction = 0.1;
        }
    } else if (skillUv.y > 1.5) {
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
    float alpha = clamp(skillColor.a * mask, 0.0, 0.97);
    if (alpha < 0.008) discard;
#ifdef SKILL_EMISSION
    // The emission target uses ONE + ONE blending. Its radiance must follow the
    // same coverage and lifetime as the translucent surface before the bloom blur.
    fragColor = vec4(tint * alpha * (0.30 + mask * 0.50) * emission, alpha);
#elif defined(SKILL_FLAT)
    fragColor = vec4(tint, alpha);
#else
    // Sample a copy, never the framebuffer being written; this is local scene refraction.
    vec2 screenUv = gl_FragCoord.xy * FrameInfo.yz;
    vec2 offset = warp * FrameInfo.yz * 3.0 * FrameInfo.w * alpha * refraction;
    vec3 scene = texture(SceneSampler, clamp(screenUv + offset, vec2(0.001), vec2(0.999))).rgb;
    vec3 tinted = mix(tint, scene + tint * 0.18, 0.22 * FrameInfo.w * min(refraction, 1.0));
    fragColor = vec4(tinted, alpha);
#endif
}
