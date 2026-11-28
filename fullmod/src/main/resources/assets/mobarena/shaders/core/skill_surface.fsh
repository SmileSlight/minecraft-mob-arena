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

float pageNoise(vec2 cell) {
    vec3 h = fract(cell.xyx * vec3(.1031,.11369,.13787));
    h += dot(h, h.yzx + 19.19);
    return fract((h.x+h.y)*h.z);
}

float pageLine(float cycles, float width) {
    float distanceToLine = abs(fract(cycles+.5)-.5);
    float aa = clamp(fwidth(cycles), .008, .20);
    return 1.0-smoothstep(width, width+aa, distanceToLine);
}

vec3 pageHighlight(vec3 color) {
    return color*min(1.0, .85/max(.001,max(color.r,max(color.g,color.b))));
}

float pageGrain(int pattern, vec2 uv, float t, float age) {
    vec2 p = uv * 2.0 - 1.0;
    if (pattern == 1) {
        const vec2 spacing = vec2(1.732051, 1.0);
        vec2 cell = p * 5.0;
        vec2 a = mod(cell, spacing)-spacing*.5;
        vec2 b = mod(cell-spacing*.5, spacing)-spacing*.5;
        vec2 q = abs(dot(a,a) < dot(b,b) ? a : b);
        float edge = .5-max(q.y, dot(q, vec2(.866025,.5)));
        return 1.0-smoothstep(.015, .03+clamp(fwidth(edge), .008,.13), edge);
    }
    if (pattern == 2) {
        float kink = abs(fract(p.y*2.2+.51)-.5) - .25;
        float seam = pageLine(p.x*2.7+p.y*.96+kink*.95, .015);
        float branch = pageLine(p.x*3.6-p.y*.74-kink*.36, .010);
        return max(seam, branch*smoothstep(.15,.72,.5+.5*sin(p.y*9.0+p.x*5.0)));
    }
    if (pattern == 3) {
        float warp = (p.x+p.y)*4.4;
        float weft = (p.x-p.y)*4.4;
        float crossLight = .56+.40*sin(3.14159*(floor(warp+.5)+floor(weft+.5))+.78);
        return max(pageLine(warp,.018)*crossLight, pageLine(weft,.025)*(1.32-crossLight));
    }
    if (pattern == 4) {
        float stream = p.x*3.0+sin(p.y*4.5-t*.8)*.47+sin(p.y*1.8+t*.3)*.34;
        return pageLine(stream,.025)*(.72+.28*cos(p.y*6.0-age*7.0));
    }
    if (pattern == 5) {
        vec2 tile = p*8.5;
        vec2 id = floor(tile);
        vec2 center = .2+.6*vec2(pageNoise(id),pageNoise(id+11.2));
        float dist = length(fract(tile)-center);
        float fleck = 1.0-smoothstep(.035,.13+clamp(fwidth(dist),0.0,.10),dist);
        return fleck*(.55+.45*sin(t*2.0+pageNoise(id)*6.28));
    }
    return pageLine(length(p)*3.6-age*.85, .022);
}

void main() {
    float time = FrameInfo.x;
    float mask;
    vec2 warp;
    float emission = 1.0;
    float refraction = 1.0;
    vec3 tint = skillColor.rgb;
    bool page = skillUv.y >= 39.5;
    bool limitHighlight = page && skillUv.y >= 41.5;
    float maxAlpha = .97;
    if (skillUv.y >= 63.5) {
        // PageSkillDecals clips the mesh to the true footprint and samples ground height.
        // These coordinates describe its local painting, including cropped cells and rotated lanes.
        int code = int(floor((skillUv.y-64.0+.001)*.5));
        bool warning = (code % 2) == 1;
        int pattern = code / 2;
        float phase = floor((skillUv.x+.001)*.5);
        vec2 uv = clamp(vec2(skillUv.x-phase*2.0, skillUv.y-float(64+2*code)), 0.0, 1.0);
        float progress = phase/255.0;
        float radial = length(uv*2.0-1.0);
        float wave = 1.0-smoothstep(.016,.105,abs(radial-(.05+progress*1.12)));
        float ink = pageGrain(pattern,uv,time,progress);
        mask = warning ? .08+.19*ink+.14*wave : .11+.30*ink+.26*wave;
        emission = warning ? .26 : .38;
        warp = vec2(0.0); refraction = 0.0;
    } else if (skillUv.y >= 61.5) {
        vec2 p = vec2(skillUv.x,skillUv.y-62.0)*2.0-1.0;
        float d = dot(p,p);
        mask = (1.0-smoothstep(.38,1.0,d))*exp(-1.75*d);
        emission = 0.0; refraction = 0.0; warp = vec2(0.0); maxAlpha = .60;
    } else if (skillUv.y >= 59.5) {
        float across = skillUv.x;
        float aa = clamp(fwidth(across), .035, .30);
        // Edges are authored strips on the exact shape, with a crisp exterior and a softer inner lip.
        float rim = smoothstep(0.0,aa,across)*(1.0-smoothstep(.66,1.0,across));
        mask = .88*rim; emission = .42;
        warp = vec2(0.0); refraction = 0.0;
    } else if (page) {
        int material = int(floor((skillUv.y-40.0+.001)*.5));
        vec2 uv = vec2(skillUv.x, skillUv.y-float(40+material*2));
        warp = vec2(0.0); refraction = 0.0;
        mask = 1.0; emission = 0.0;
        if (material == 0) {
            // Authored bone, char and metal retain their albedo and flat face shading.
            maxAlpha = 1.0;
        } else if (material == 1) {
            float glint = .5+.5*cos(uv.x*6.0+uv.y*5.0-time*.90);
            mask = .84+.12*glint; emission = .06; refraction = .28;
            warp = vec2(sin(uv.y*5.0+time*.7), cos(uv.x*5.0-time*.65));
        } else if (material == 3) {
            float grain = .5+.5*sin(uv.x*11.0+time*.71)*cos(uv.y*8.0-time*.86);
            float dist = length(uv*2.0-1.0);
            mask = (1.0-smoothstep(.28,1.36,dist))*(.72+.24*grain);
            emission = .12; maxAlpha = .65;
        } else {
            float travel = .5+.5*cos(uv.y*9.0-uv.x*3.0-time*(material == 2 ? 2.9 : 1.45));
            mask = .74+.22*travel;
            emission = mix(.55, material == 2 ? .83 : .74, travel);
        }
    } else if (skillUv.y >= 31.5) {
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
    if (limitHighlight) tint = pageHighlight(tint);
    float alpha = clamp(skillColor.a * mask, 0.0, maxAlpha);
    if (alpha < 0.008) discard;
#ifdef SKILL_EMISSION
    // The emission target uses ONE + ONE blending. Its radiance must follow the
    // same coverage and lifetime as the translucent surface before the bloom blur.
    float bloom = page ? emission : (0.30 + mask * 0.50) * emission;
    fragColor = vec4(tint * alpha * bloom, alpha);
#elif defined(SKILL_FLAT)
    fragColor = vec4(tint, alpha);
#else
    // Sample a copy, never the framebuffer being written; this is local scene refraction.
    vec2 screenUv = gl_FragCoord.xy * FrameInfo.yz;
    vec2 offset = warp * FrameInfo.yz * 3.0 * FrameInfo.w * alpha * refraction;
    vec3 scene = texture(SceneSampler, clamp(screenUv + offset, vec2(0.001), vec2(0.999))).rgb;
    vec3 tinted = mix(tint, scene + tint * 0.18, 0.22 * FrameInfo.w * min(refraction, 1.0));
    if (limitHighlight) tinted = pageHighlight(tinted);
    fragColor = vec4(tinted, alpha);
#endif
}
