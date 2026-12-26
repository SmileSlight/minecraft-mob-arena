#version 330

layout(std140) uniform SkillFrame {
    vec4 FrameInfo;
};

#if !defined(SKILL_EMISSION) && !defined(SKILL_FLAT)
uniform sampler2D SceneSampler;
#endif
uniform sampler2D HoneycombSampler;
uniform sampler2D NoiseSampler;

in vec2 skillUv;
in vec4 skillColor;
out vec4 fragColor;

float pageNoise(vec2 cell) {
    vec3 h = fract(cell.xyx * vec3(.1031,.11369,.13787));
    h += dot(h, h.yzx + 19.19);
    return fract((h.x+h.y)*h.z);
}

float lolValueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = pageNoise(i);
    float b = pageNoise(i + vec2(1.0, 0.0));
    float c = pageNoise(i + vec2(0.0, 1.0));
    float d = pageNoise(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float lolFbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        v += amp * lolValueNoise(p);
        p = rot * p * 2.07 + vec2(1.7, 9.2);
        amp *= 0.5;
    }
    return v;
}

// Procedural Voronoi edge distance (0 right on crack seams, larger inside cells)
float lolVoronoiEdge(vec2 x) {
    vec2 n = floor(x);
    vec2 f = fract(x);
    float d1 = 8.0;
    float d2 = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = vec2(pageNoise(n + g), pageNoise(n + g + vec2(17.3, 31.7)));
            vec2 r = g + o - f;
            float d = dot(r, r);
            if (d < d1) {
                d2 = d1;
                d1 = d;
            } else if (d < d2) {
                d2 = d;
            }
        }
    }
    return sqrt(d2) - sqrt(d1);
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
    bool limitHighlight = false;
    float maxAlpha = .97;
    if (skillUv.y >= 173.5) {
        // MatchProjectiles: only the received flight segments carry a wake.
        warp = vec2(0.0);
        refraction = 0.0;
        if (skillUv.y >= 179.5) {
            bool wake = skillUv.y >= 181.5;
            float across = abs((skillUv.y - (wake ? 182.5 : 180.5)) * 2.0);
            if (wake) across /= max(.1, .12 + .88*skillUv.x);
            float spine = 1.0 - smoothstep(.025, .29, across);
            mask = .56 * (1.0 - smoothstep(.13, 1.0, across)) + .42 * spine;
            if (wake) mask *= 1.0 - smoothstep(.89, 1.0, skillUv.x);
            tint = mix(tint, vec3(1.0), .56 * spine);
            emission = .63 + .62 * spine;
        } else if (skillUv.y >= 177.5) {
            vec2 p = (skillUv - vec2(.5, 178.5)) * 2.0;
            float r = length(p);
            float rays = exp(-abs(p.x * p.y) * 61.0) * (1.0 - smoothstep(.12, 1.0, r));
            float core = 1.0 - smoothstep(.04, .34, r);
            mask = core + .49 * rays + .45 * (1.0 - smoothstep(.08, .78, r));
            tint = mix(tint, vec3(1.0), .92 * core);
            emission = .82 + .64 * core;
        } else {
            // Reconstruct a smooth front hemisphere inside the glow, even for tiny distant shots.
            bool cannon = skillUv.y >= 175.5;
            vec2 p = (skillUv - vec2(.5, cannon ? 176.5 : 174.5)) * 3.5;
            float r = length(p);
            float aa = clamp(fwidth(r), .008, .18);
            float body = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, r);
            float aura = exp(-abs(r - .98) * 4.2) * (1.0 - smoothstep(1.1, 1.72, r));
            vec3 n = vec3(p, sqrt(max(0.0, 1.0 - r*r)));
            float key = clamp(dot(n, vec3(-.45,.67,.59)), 0.0, 1.0);
            float glint = pow(key, 24.0);
            float rim = 1.0 - smoothstep(.023, .105 + aa, abs(r - .916));
            if (cannon) {
                // Blued steel, a warm rotating retaining band and a hot groove.
                float seam = abs(dot(p, vec2(cos(time*6.0), sin(time*6.0))) + .28*n.z);
                float brass = 1.0 - smoothstep(.13, .16 + aa, seam);
                float vent = 1.0 - smoothstep(.025, .055 + aa, seam);
                vec3 steel = mix(vec3(.065,.07,.105), tint, .31) * (.44 + .86 * key);
                vec3 shell = mix(steel, vec3(.97,.66,.29) * (.5 + key * .5), brass);
                shell = mix(shell, tint, max(vent, .78 * rim)) + vec3(.76) * glint;
                tint = mix(tint, shell, body);
                mask = body + .35 * aura;
                emission = .23 + .5 * rim + .7 * vent + .45 * glint;
            } else {
                // A white-hot center under a revolving crescent and a cooler glass limb.
                float core = 1.0 - smoothstep(.12, .65, r);
                float latitude = dot(p, vec2(cos(time*4.0), sin(time*4.0))) + .58*n.z;
                float strand = 1.0 - smoothstep(.008, .078 + aa, abs(latitude - .09));
                float lens = (.57 + .4*key) * (.9 + .1*sin(8.0*n.z - time*7.0));
                float highlight = clamp(.98*core + .55*strand + .79*glint + .52*rim, 0.0, 1.0);
                tint = mix(tint, mix(tint * lens, vec3(1.0), highlight), body);
                mask = body * (.83 + .15 * highlight) + .35 * aura;
                emission = .73 + .55 * highlight;
                warp = p;
                refraction = .19 * rim;
            }
        }
    } else if (skillUv.y >= 160.5) {
        // The UV disk spans the front cap to the perspective tangent, plus a narrow halo.
        // Bend the reflections around the limb and keep the center clear for the hero.
        bool guard = skillUv.y > 168.0;
        bool honey = !guard && skillUv.y > 164.0;
        vec2 p = skillUv - vec2(0.0, guard ? 170.0 : (honey ? 166.0 : 162.0));
        float r = length(p);
        float aa = clamp(fwidth(r), .002, .045);
        float facing = sqrt(max(0.0, 1.0 - r*r));
        float edge = 1.0 - smoothstep(.99 - aa, 1.01 + aa, r);
        float fresnel = pow(1.0 - facing, 1.24);
        float core = 1.0 - smoothstep(.003, .014 + aa, abs(r - .986));
        float haze = exp(-abs(r - .98)*27.0) * (1.0 - smoothstep(1.01, 1.08, r));
        vec2 normal = p / max(r,.001);
        vec2 light = vec2(cos(.49*time),sin(.49*time));
        float glint = pow(max(0.0, dot(normal, light)), 28.0)
                    + .72 * pow(max(0.0, dot(normal, -light)), 14.0);
        float arc = dot(p, vec2(-.48,.877)) + .16*facing;
        // Broad cool reflection under a narrow light catch on the upper curve.
        float crest = smoothstep(.62, .96, arc);
        float catchLight = smoothstep(.89, .98, arc) * (1.0 - smoothstep(.0,.20,abs(facing-.44)));
        float reflected = smoothstep(.4,.99,-arc) * smoothstep(.57,.88,r);
        float shimmer = pow(max(0.0, dot(normal, light)), 112.0);
        float silk = .5 + .5*sin(p.x*3.6 + p.y*5.0 - .9*time + facing*3.0);
        float wave = .89 + .027*sin(.9*time + p.x*3.4) + .028*p.y;
        float thread = (1.0 - smoothstep(.002, .009 + aa,abs(r-wave))) * pow(silk, 4.0);
        float cells = 0.0;
        if (honey) {
            // Fine, continuous honeycomb in the glaze, with no floating tiles.
            vec2 tile = 4.5*p / (.8 + .35*facing) + vec2(0.0, -.12*time);
            vec2 period = vec2(1.0, 1.732051);
            vec2 a = mod(tile, period) - .5*period;
            vec2 b = mod(tile + .5*period, period) - .5*period;
            vec2 h = abs(dot(a,a) < dot(b,b) ? a : b);
            float d = max(h.x, dot(h, vec2(.5,.866025)));
            cells = smoothstep(.448,.498,d) * smoothstep(.18,.78,r) * (.35+.65*silk);
        }
        mask = edge*(.043 + .39*fresnel + .18*crest + .18*catchLight + .21*thread + .28*cells
                      + .16*reflected + .16*shimmer*fresnel)
             + core*(.46 + .26*glint) + haze*(.19+.22*glint);
        tint = mix(tint * (.76 + .24*silk), vec3(1.0), .26*core + .33*glint*core + .46*catchLight);
        emission = .08 + .39*core + .45*glint*haze + .21*thread + .19*catchLight;
        if (guard) {
            // Bone inlay follows the curvature of the jade guard, visible from either side.
            float x = abs(p.x);
            float y = p.y + .39*x*x - .09*x;
            float spine = 1.0 - smoothstep(.021,.033+aa,x);
            float rib = abs(fract(y*3.3+.5)-.5);
            float ribs = (1.0 - smoothstep(.045,.073+3.3*aa,rib)) * (1.0-smoothstep(.38,.75,x));
            float crestMask = (1.0-smoothstep(.54,.77,r)) * max(ribs,spine);
            mask += .21*edge + .51*crestMask;
            tint = mix(tint,vec3(.98,.99,.90),crestMask);
            emission += .16*crestMask;
        }
        warp = p;
        refraction = .16*fresnel;
        maxAlpha = .91;
    } else if (skillUv.y >= 119.5) {
        // Extended LOL / Dota2 procedural terrain shader grammars (v = 120..133 -> extMode 0..6 => lolMode 5..11)
        // ALL use seamless planar uv in [0,1]^2 (p = uv*2-1) -> ZERO polar angular seam, ZERO bright wedge!
        int extMode = int(floor((skillUv.y - 120.0 + 0.001) * 0.5));
        vec2 uv = vec2(skillUv.x, clamp(skillUv.y - float(120 + extMode * 2), 0.0, 1.0));
        vec2 p = uv * 2.0 - 1.0;
        float r = length(p);
        float ang = atan(p.y, p.x);
        // Guaranteed soft perimeter feather so NO planar terrain quad can EVER exhibit a razor-sharp rectangle cut!
        float uvBoxFade = smoothstep(0.0, 0.16, uv.x) * smoothstep(1.0, 0.84, uv.x)
                        * smoothstep(0.0, 0.16, uv.y) * smoothstep(1.0, 0.84, uv.y);
        warp = vec2(0.0);
        refraction = 0.0;
        if (extMode == 0) {
            // lolMode 5: Ender Dragon Draconic Void-Wing Rift & Amethyst Spine Sigil (unique to Ender Dragon!)
            float n = lolFbm(p * 3.4 + vec2(0.0, time * 0.30));
            float edge = 1.0 - smoothstep(0.58, 1.0, r + (n - 0.5) * 0.30);
            // Sweeping twin dragon-wing chevrons + central jagged void spine
            float wingArc = abs(abs(p.x) * 1.15 - (0.35 + 0.42 * cos(p.y * 2.6 - time * 0.9)));
            float wingRune = (1.0 - smoothstep(0.03, 0.095, wingArc)) * (1.0 - smoothstep(0.45, 0.92, r));
            float spine = (1.0 - smoothstep(0.025, 0.085, abs(p.x + sin(p.y * 8.0 - time * 3.5) * 0.07)))
                    * (1.0 - smoothstep(0.15, 0.92, abs(p.y)));
            float burst = (1.0 - smoothstep(0.04, 0.16, r)) * (0.7 + 0.3 * sin(time * 6.0));
            float sigil = clamp(wingRune * 0.95 + spine * 1.05 + burst, 0.0, 1.3);
            float crystalRim = smoothstep(0.48, 0.90, r) * (0.55 + 0.45 * lolFbm(p * 7.0));
            vec3 voidBase = mix(vec3(0.08, 0.02, 0.15), skillColor.rgb * 0.85, crystalRim);
            vec3 dragonGlow = mix(vec3(0.86, 0.32, 1.0), vec3(1.0, 0.88, 1.0), clamp(spine + burst, 0.0, 1.0));
            tint = mix(voidBase, dragonGlow, clamp(sigil * 0.92, 0.0, 1.0));
            mask = clamp(edge * (0.48 + 0.45 * crystalRim + sigil * 0.78), 0.0, 1.0);
            emission = 0.28 + sigil * 1.35 + crystalRim * 0.45;
            maxAlpha = 0.92;
        } else if (extMode == 1) {
            // lolMode 6: Seamless Abyssal Whirlpool & Concentric Water Caustics (ZERO angular seam, ZERO wedge!)
            float n = lolFbm(p * 3.5 + vec2(cos(time * 0.5), sin(time * 0.5)) * 0.6);
            float edge = 1.0 - smoothstep(0.76, 1.0, r + (n - 0.5) * 0.14);
            // Smooth 360-degree periodic spiral arm math using sin(k*ang + log(r))!
            float spiral = 0.5 + 0.5 * sin(ang * 5.0 + log(r + 0.12) * 7.5 - time * 2.8 + n * 2.2);
            float rings = 0.5 + 0.5 * sin(r * 18.0 - time * 4.2 + n * 2.8);
            float foamLines = smoothstep(0.66, 0.88, spiral * 0.65 + rings * 0.52) * smoothstep(0.14, 0.42, r);
            float abyssCenter = 1.0 - smoothstep(0.05, 0.34, r);
            vec3 deepNavy = mix(skillColor.rgb * 0.36, vec3(0.01, 0.06, 0.11), abyssCenter);
            vec3 turquoise = mix(deepNavy, skillColor.rgb * 1.12, smoothstep(0.18, 0.82, r));
            tint = mix(turquoise, vec3(0.88, 0.99, 1.0), foamLines * 0.86);
            mask = clamp(edge * (0.62 + 0.38 * foamLines + abyssCenter * 0.28), 0.0, 1.0);
            emission = 0.18 + foamLines * 0.78;
            refraction = 0.55 * (1.0 - foamLines * 0.7);
            warp = vec2(-p.y, p.x) * (0.6 + 0.4 * spiral);
            maxAlpha = 0.88;
        } else if (extMode == 2) {
            // lolMode 7: Organic pulverized earth & dark irregular soil depression (ZERO radial starburst rays!)
            float n1 = lolFbm(p * 3.8);
            float n2 = lolFbm(p * 8.2 + vec2(n1 * 1.4, -n1 * 1.1));
            float edge = (1.0 - smoothstep(0.42, 0.96, r + (n1 - 0.5) * 0.44)) * uvBoxFade;
            float grit = smoothstep(0.35, 0.78, n2);
            float depression = 1.0 - smoothstep(0.08, 0.65, r + (n1 - 0.5) * 0.30);
            vec3 darkEarth = mix(vec3(0.08, 0.075, 0.07), skillColor.rgb * 0.34, grit * 0.55);
            tint = mix(darkEarth, skillColor.rgb * 0.62, smoothstep(0.68, 0.92, n2) * 0.45);
            mask = clamp(edge * (0.44 + 0.32 * depression + 0.24 * grit), 0.0, 0.78);
            emission = smoothstep(0.74, 0.94, n2) * 0.22;
            maxAlpha = 0.74;
        } else if (extMode == 3) {
            // lolMode 8: Bubbling Acid / Toxic Spore Bog (Cave Spider — popping circular bubbles, NO cracks!)
            float n = lolFbm(p * 3.2 + vec2(time * 0.2, -time * 0.15));
            float edge = 1.0 - smoothstep(0.55, 0.98, r + (n - 0.5) * 0.38);
            vec2 g = p * 3.4;
            vec2 id = floor(g);
            vec2 f = fract(g);
            float rnd = pageNoise(id);
            float phase = fract(time * (0.55 + rnd * 0.45) + rnd * 6.28);
            vec2 center = vec2(0.25 + 0.5 * pageNoise(id + 3.1), 0.25 + 0.5 * pageNoise(id + 9.7));
            float bd = length(f - center);
            float bRadius = 0.08 + 0.28 * phase;
            float bubbleRing = (1.0 - smoothstep(0.015, 0.055, abs(bd - bRadius))) * (1.0 - phase);
            float bubbleFill = (1.0 - smoothstep(0.0, bRadius, bd)) * (1.0 - phase) * 0.35;
            vec3 sludge = mix(vec3(0.03, 0.16, 0.05), skillColor.rgb * 0.75, n);
            vec3 acidNeon = vec3(0.32, 1.0, 0.42);
            tint = mix(sludge, acidNeon, clamp(bubbleRing * 1.15 + bubbleFill, 0.0, 1.0));
            mask = clamp(edge * (0.64 + 0.36 * n + bubbleRing * 0.65), 0.0, 1.0);
            emission = 0.16 + bubbleRing * 1.35 + bubbleFill * 0.45;
            maxAlpha = 0.90;
        } else if (extMode == 4) {
            // lolMode 9: Branching Electric Static / Lichtenberg Arc Field (Charged Creeper & Storm Surge!)
            float flicker = 0.72 + 0.28 * sin(time * 24.0 + p.x * 9.0);
            float n = lolFbm(p * 4.0 + vec2(floor(time * 12.0) * 0.37));
            float edge = 1.0 - smoothstep(0.55, 0.98, r + (n - 0.5) * 0.35);
            float boltA = 1.0 - smoothstep(0.02, 0.09, abs(sin(p.x * 7.5 + sin(p.y * 8.0 + floor(time * 10.0)) * 1.6)));
            float boltB = 1.0 - smoothstep(0.02, 0.08, abs(sin(p.y * 7.5 - sin(p.x * 9.0 - floor(time * 12.0)) * 1.4)));
            float arc = clamp((boltA + boltB) * flicker * (1.0 - smoothstep(0.35, 0.96, r)), 0.0, 1.2);
            vec3 ozone = vec3(0.04, 0.08, 0.16);
            vec3 elec = mix(skillColor.rgb * 1.25, vec3(0.88, 0.98, 1.0), smoothstep(0.45, 0.95, arc));
            tint = mix(ozone, elec, clamp(arc * 0.95, 0.0, 1.0));
            mask = clamp(edge * (0.45 + arc * 0.85), 0.0, 1.0);
            emission = arc * 1.65;
            maxAlpha = 0.92;
        } else if (extMode == 5) {
            // lolMode 10: Mathematically Exact Rotating Black & White Yin-Yang Koi Fish (太极阴阳鱼)!
            if (r > 1.0) discard;
            float rot = -time * 0.85;
            float cs = cos(rot), sn = sin(rot);
            vec2 q = vec2(p.x * cs - p.y * sn, p.x * sn + p.y * cs);
            // Analytical S-curve Yin-Yang SDF!
            float dTop = length(q - vec2(0.0, 0.5));
            float dBot = length(q - vec2(0.0, -0.5));
            float aa = 0.025;
            float yang = smoothstep(-aa, aa, q.x);
            yang = mix(yang, 1.0, 1.0 - smoothstep(0.5 - aa, 0.5 + aa, dTop));
            yang = mix(yang, 0.0, 1.0 - smoothstep(0.5 - aa, 0.5 + aa, dBot));
            // Contrasting Koi Fish Eyes (black dot in white head, white dot in black head)!
            yang = mix(yang, 0.0, 1.0 - smoothstep(0.135 - aa, 0.135 + aa, dTop));
            yang = mix(yang, 1.0, 1.0 - smoothstep(0.135 - aa, 0.135 + aa, dBot));
            float rimGold = smoothstep(0.92, 0.96, r) * (1.0 - smoothstep(0.985, 1.0, r));
            vec3 inkCol = mix(vec3(0.025, 0.03, 0.045), vec3(0.96, 0.97, 0.99), yang);
            tint = mix(inkCol, vec3(0.90, 0.76, 0.36), rimGold * 0.78);
            mask = smoothstep(1.0, 0.96, r) * (0.94 + 0.04 * yang);
            emission = yang * 0.06 + rimGold * 0.55;
            maxAlpha = 0.96;
        } else if (extMode == 6) {
            // lolMode 11: Scorched Ash Ring & Dancing Cinder Embers (Blaze — distinct from Magma Cube tectonic plates!)
            float n1 = lolFbm(p * 3.8 + vec2(0.0, -time * 0.45));
            float n2 = lolFbm(p * 7.5 + vec2(n1 * 1.4, -time * 0.9));
            float edge = 1.0 - smoothstep(0.50, 0.98, r + (n1 - 0.5) * 0.42);
            float embers = smoothstep(0.68, 0.86, n2) * (1.0 - smoothstep(0.25, 0.92, r));
            float heatRim = smoothstep(0.45, 0.72, r) * (1.0 - smoothstep(0.76, 0.98, r)) * n1;
            vec3 ash = mix(vec3(0.07, 0.04, 0.03), vec3(0.22, 0.08, 0.03), n1);
            vec3 fire = mix(skillColor.rgb * 1.3, vec3(1.0, 0.95, 0.65), embers);
            tint = mix(ash, fire, clamp(embers * 1.15 + heatRim * 0.85, 0.0, 1.0));
            mask = clamp(edge * (0.58 + 0.42 * n1 + embers * 0.65), 0.0, 1.0);
            emission = embers * 1.75 + heatRim * 0.85;
            maxAlpha = 0.92;
        } else if (extMode == 7) {
            // lolMode 12: Blaze Smoldering Coal Bed & Organic Heat Distortion (ZERO dashed gear circles!)
            float n1 = lolFbm(p * 4.2 + vec2(0.0, -time * 0.65));
            float n2 = lolFbm(p * 9.0 + vec2(n1 * 1.6, -time * 1.3));
            float edge = (1.0 - smoothstep(0.42, 0.96, r + (n1 - 0.5) * 0.45)) * uvBoxFade;
            float hotCoal = smoothstep(0.58, 0.84, n2);
            vec3 soot = vec3(0.08, 0.03, 0.015);
            vec3 solar = mix(skillColor.rgb * 1.25, vec3(1.0, 0.92, 0.58), hotCoal);
            tint = mix(soot, solar, clamp(hotCoal * 0.92 + n1 * 0.24, 0.0, 1.0));
            mask = clamp(edge * (0.48 + hotCoal * 0.52), 0.0, 0.86);
            emission = 0.12 + hotCoal * 1.35;
            maxAlpha = 0.84;
        } else if (extMode == 8) {
            // lolMode 13: Organic Underwater Sun-Caustic Ripples (ZERO concentric wavy rings!)
            float n1 = lolFbm(p * 3.6 + vec2(time * 0.22, -time * 0.18));
            float edge = (1.0 - smoothstep(0.46, 0.96, r + (n1 - 0.5) * 0.38)) * uvBoxFade;
            float causticA = 1.0 - smoothstep(0.03, 0.19, lolVoronoiEdge(p * 3.4 + vec2(n1 * 0.9, time * 0.28)));
            float causticB = 1.0 - smoothstep(0.03, 0.22, lolVoronoiEdge(p * 4.8 - vec2(time * 0.20, n1 * 0.8)));
            float caustic = clamp(causticA * 0.72 + causticB * 0.52, 0.0, 1.0);
            vec3 abyss = mix(vec3(0.02, 0.12, 0.15), skillColor.rgb * 0.65, n1);
            tint = mix(abyss, vec3(0.76, 1.0, 0.98), caustic * 0.85);
            mask = clamp(edge * (0.34 + caustic * 0.58), 0.0, 0.78);
            emission = 0.10 + caustic * 0.82;
            refraction = 0.48;
            warp = vec2(n1 - 0.5, causticA - 0.5) * 0.45;
            maxAlpha = 0.78;
        } else if (extMode == 9) {
            // lolMode 14: Enderman Organic Deep-Void Starfield Rift (ZERO dashed circle or eye doodle!)
            float n = lolFbm(p * 3.4 + vec2(time * 0.15, -time * 0.20));
            float edge = (1.0 - smoothstep(0.38, 0.96, r + (n - 0.5) * 0.48)) * uvBoxFade;
            vec2 sg = p * 5.2;
            vec2 sid = floor(sg);
            vec2 sf = fract(sg) - 0.5;
            float star = (1.0 - smoothstep(0.04, 0.16, length(sf))) * step(0.66, pageNoise(sid + 1.9));
            float twinkle = 0.55 + 0.45 * sin(time * 5.5 + pageNoise(sid) * 6.28);
            vec3 voidDark = mix(vec3(0.03, 0.01, 0.07), skillColor.rgb * 0.42, n * 0.65);
            tint = mix(voidDark, vec3(0.62, 1.0, 0.82), star * twinkle);
            mask = clamp(edge * (0.58 + 0.30 * n + star * 0.55), 0.0, 0.86);
            emission = 0.10 + star * twinkle * 1.45;
            maxAlpha = 0.86;
        } else if (extMode == 10) {
            // lolMode 15: Phantom Rimless Midnight Indigo Dream-Fog (ZERO hard circle border!)
            float n = lolFbm(p * 2.8 + vec2(time * 0.22, -time * 0.18));
            float n2 = lolFbm(p * 5.4 + vec2(-time * 0.16, n * 1.4));
            float edge = (1.0 - smoothstep(0.36, 0.96, r + (n - 0.5) * 0.48)) * uvBoxFade;
            float wisps = smoothstep(0.36, 0.80, n2);
            vec3 night = mix(vec3(0.03, 0.04, 0.12), skillColor.rgb * 0.72, wisps);
            tint = mix(night, vec3(0.86, 0.92, 1.0), smoothstep(0.72, 0.92, n2) * 0.65);
            mask = clamp(edge * (0.40 + 0.48 * wisps), 0.0, 0.78);
            emission = 0.12 + wisps * 0.55;
            maxAlpha = 0.76;
        } else if (extMode == 11) {
            // lolMode 16: Piglin / Brute Blackstone Ash & Molten Gold-Dust Veins (ZERO dashed circle/octagon!)
            float n1 = lolFbm(p * 3.8 + vec2(0.0, time * 0.12));
            float vEdge = lolVoronoiEdge(p * 3.4 + vec2(n1 * 1.1));
            float edge = (1.0 - smoothstep(0.42, 0.96, r + (n1 - 0.5) * 0.44)) * uvBoxFade;
            float goldVein = (1.0 - smoothstep(0.02, 0.12, vEdge)) * (1.0 - smoothstep(0.35, 0.92, r));
            vec3 blackstone = mix(vec3(0.09, 0.07, 0.065), vec3(0.18, 0.14, 0.12), n1);
            vec3 moltenGold = mix(skillColor.rgb * 1.25, vec3(1.0, 0.96, 0.68), goldVein);
            tint = mix(blackstone, moltenGold, clamp(goldVein * 0.95, 0.0, 1.0));
            mask = clamp(edge * (0.48 + goldVein * 0.62), 0.0, 0.84);
            emission = goldVein * 1.25;
            maxAlpha = 0.84;
        } else if (extMode == 12) {
            // lolMode 17: Pillager Organic Black-Powder Soot & Ember Flecks (ZERO concentric circles!)
            float n = lolFbm(p * 4.4);
            float n2 = lolFbm(p * 8.6 + vec2(n * 1.3));
            float edge = (1.0 - smoothstep(0.40, 0.96, r + (n - 0.5) * 0.44)) * uvBoxFade;
            float sparks = smoothstep(0.72, 0.90, n2) * (1.0 - smoothstep(0.20, 0.90, r));
            vec3 powder = mix(vec3(0.07, 0.06, 0.07), vec3(0.18, 0.08, 0.08), n);
            tint = mix(powder, mix(skillColor.rgb * 1.2, vec3(1.0, 0.90, 0.66), 0.5), sparks);
            mask = clamp(edge * (0.44 + 0.30 * n + sparks * 0.55), 0.0, 0.80);
            emission = sparks * 1.35;
            maxAlpha = 0.80;
        } else if (extMode == 13) {
            // lolMode 18: Silverfish Subterranean Fractured Bedrock Dust (soft-feathered edges!)
            float n = lolFbm(p * 4.2);
            float edge = (1.0 - smoothstep(0.44, 0.96, r + (n - 0.5) * 0.40)) * uvBoxFade;
            float crack = 1.0 - smoothstep(0.02, 0.11, lolVoronoiEdge(p * 4.0 + n * 0.8));
            vec3 stone = mix(vec3(0.18, 0.21, 0.24), vec3(0.36, 0.40, 0.44), n);
            tint = mix(stone, mix(skillColor.rgb * 1.15, vec3(0.84, 0.96, 1.0), 0.45), crack * 0.82);
            mask = clamp(edge * (0.48 + crack * 0.48), 0.0, 0.84);
            emission = crack * 0.72;
            maxAlpha = 0.84;
        } else if (extMode == 14) {
            // lolMode 19: Spectral Bone-Ash & Drifting Jade Soul-Mist (ZERO dashed outer ring or radial spokes!)
            float n1 = lolFbm(p * 3.4 + vec2(time * 0.20, -time * 0.25));
            float n2 = lolFbm(p * 6.5 + vec2(n1 * 1.5, time * 0.35));
            float edge = (1.0 - smoothstep(0.38, 0.96, r + (n1 - 0.5) * 0.46)) * uvBoxFade;
            float wisp = smoothstep(0.42, 0.84, n2);
            vec3 tomb = mix(vec3(0.04, 0.08, 0.08), skillColor.rgb * 0.75, wisp);
            tint = mix(tomb, vec3(0.92, 0.98, 0.92), smoothstep(0.70, 0.92, n2) * 0.65);
            mask = clamp(edge * (0.36 + 0.46 * wisp), 0.0, 0.76);
            emission = 0.10 + wisp * 0.62;
            maxAlpha = 0.76;
        } else if (extMode == 15) {
            // lolMode 20: Slime Elastic Translucent Emerald Gel Puddle & Glossy Rim Specular (Zac style!)
            float wobble = 0.06 * sin(ang * 5.0 + time * 3.6) + 0.04 * cos(ang * 3.0 - time * 2.5);
            float n = lolFbm(p * 3.0 + vec2(time * 0.35, time * 0.25));
            float edge = 1.0 - smoothstep(0.68, 0.96, r + wobble);
            float rimGloss = smoothstep(0.58, 0.82, r + wobble) * (1.0 - smoothstep(0.84, 0.96, r + wobble));
            float specular = smoothstep(0.64, 0.86, n) * (1.0 - smoothstep(0.65, 0.92, r));
            float bounceRing = (1.0 - smoothstep(0.025, 0.085, abs(r - fract(time * 0.75) * 0.88))) * (1.0 - fract(time * 0.75));
            vec3 gelDeep = mix(vec3(0.06, 0.34, 0.09), skillColor.rgb * 1.05, 0.45 + 0.45 * n);
            vec3 wetShine = vec3(0.84, 1.0, 0.76);
            tint = mix(gelDeep, wetShine, clamp(rimGloss * 0.72 + specular * 0.58 + bounceRing * 0.65, 0.0, 1.0));
            mask = clamp(edge * (0.56 + rimGloss * 0.36 + specular * 0.28 + bounceRing * 0.35), 0.0, 1.0);
            emission = 0.14 + rimGloss * 0.65 + specular * 0.55 + bounceRing * 0.75;
            refraction = 0.60;
            warp = p * (0.35 + 0.25 * n);
            maxAlpha = 0.84;
        } else if (extMode == 16) {
            // lolMode 21: Spider / Spider Jockey Crimson-Black Orb-Weaver Web Trap (Elise/Broodmother style!)
            float edge = 1.0 - smoothstep(0.76, 1.0, r);
            float spokes = pow(abs(cos(ang * 6.0)), 18.0) * smoothstep(0.06, 0.16, r);
            // Inward-scalloped catenary silk rings between 12 spokes!
            float sector = abs(fract(ang * 1.90986) - 0.5) * 2.0; // 12 sectors
            float sag = 0.055 * (1.0 - sector * sector);
            float rings = (1.0 - smoothstep(0.02, 0.065, abs(fract((r + sag) * 3.6) - 0.5))) * smoothstep(0.14, 0.22, r);
            float web = clamp(spokes * 1.05 + rings * 0.95, 0.0, 1.2);
            vec3 darkSilk = vec3(0.08, 0.02, 0.04);
            vec3 silkCol = mix(skillColor.rgb * 1.15, vec3(0.98, 0.92, 0.94), clamp(spokes * 0.65 + rings * 0.45, 0.0, 1.0));
            tint = mix(darkSilk, silkCol, clamp(web * 0.95, 0.0, 1.0));
            mask = clamp(edge * (0.28 + web * 0.88), 0.0, 1.0);
            emission = 0.12 + web * 0.78;
            maxAlpha = 0.90;
        } else if (extMode == 17) {
            // lolMode 22: Stray Glacial Frostbite 6-Fold Ice-Crystal Star & Rime Shatter (Ashe/Lissandra style!)
            float n = lolFbm(p * 4.5);
            float edge = 1.0 - smoothstep(0.68, 1.0, r + (n - 0.5) * 0.22);
            // Sharp 6-fold hexagonal crystal branches + diamond frost ring
            float hexA = mod(ang + 3.14159, 1.047198) - 0.523599;
            float branch = (1.0 - smoothstep(0.02, 0.07, abs(sin(hexA)) * r)) * (1.0 - smoothstep(0.12, 0.92, r));
            float chevron = (1.0 - smoothstep(0.02, 0.065, abs(fract(r * 3.2 - abs(hexA) * 1.1) - 0.5))) * smoothstep(0.24, 0.40, r) * (1.0 - smoothstep(0.75, 0.94, r));
            float crystalRim = 1.0 - smoothstep(0.022, 0.075, abs(r * cos(hexA) - 0.72));
            float ice = clamp(branch * 0.95 + chevron * 0.80 + crystalRim * 1.05, 0.0, 1.3);
            vec3 glacier = mix(vec3(0.05, 0.16, 0.28), skillColor.rgb * 0.95, 0.45 + 0.45 * n);
            vec3 frostPeak = vec3(0.88, 0.98, 1.0);
            tint = mix(glacier, frostPeak, clamp(ice * 0.90, 0.0, 1.0));
            mask = clamp(edge * (0.48 + 0.28 * n + ice * 0.75), 0.0, 1.0);
            emission = 0.22 + ice * 1.15;
            refraction = 0.45;
            warp = p * 0.28;
            maxAlpha = 0.90;
        } else if (extMode == 18) {
            // lolMode 23: Warden Deep-Dark Bioluminescent Sculk Veins & Acoustic Sonar Pulse (Deep Dark + Ekko!)
            float n = lolFbm(p * 3.6 + vec2(0.0, time * 0.14));
            float edge = 1.0 - smoothstep(0.68, 1.0, r + (n - 0.5) * 0.22);
            float vein = 1.0 - smoothstep(0.02, 0.085, lolVoronoiEdge(p * 3.2 + n * 0.65));
            float breath = 0.55 + 0.45 * sin(time * 3.2 - r * 5.0);
            float sonarA = (1.0 - smoothstep(0.018, 0.065, abs(r - fract(time * 0.85)))) * (1.0 - fract(time * 0.85));
            float sonarB = (1.0 - smoothstep(0.018, 0.065, abs(r - fract(time * 0.85 + 0.5)))) * (1.0 - fract(time * 0.85 + 0.5));
            float sonar = clamp(sonarA + sonarB, 0.0, 1.2);
            vec3 sculkDark = vec3(0.01, 0.06, 0.08);
            vec3 sculkTeal = mix(skillColor.rgb * 1.15, vec3(0.55, 1.0, 0.98), clamp(sonar + vein * 0.4, 0.0, 1.0));
            tint = mix(sculkDark, sculkTeal, clamp(vein * breath * 0.85 + sonar * 1.05, 0.0, 1.0));
            mask = clamp(edge * (0.64 + vein * 0.45 + sonar * 0.65), 0.0, 1.0);
            emission = vein * breath * 0.88 + sonar * 1.55;
            refraction = sonar * 0.65;
            warp = p * sonar * 0.85;
            maxAlpha = 0.94;
        } else if (extMode == 19) {
            // lolMode 24: Rimless Charred Nether-Obsidian Soot & Smoldering Ember Cracks (ZERO dashed circle, ZERO wavy 4-petal blob!)
            float n1 = lolFbm(p * 3.8 + vec2(-time * 0.14, time * 0.18));
            float vEdge = lolVoronoiEdge(p * 3.6 + vec2(n1 * 1.0));
            float edge = (1.0 - smoothstep(0.38, 0.96, r + (n1 - 0.5) * 0.46)) * uvBoxFade;
            float crack = (1.0 - smoothstep(0.015, 0.095, vEdge)) * (1.0 - smoothstep(0.28, 0.90, r));
            vec3 soot = mix(vec3(0.04, 0.03, 0.04), vec3(0.11, 0.06, 0.05), n1);
            vec3 emberCol = mix(skillColor.rgb * 1.25, vec3(1.0, 0.88, 0.68), crack * 0.65);
            tint = mix(soot, emberCol, clamp(crack * 0.90, 0.0, 1.0));
            mask = clamp(edge * (0.42 + 0.22 * n1 + crack * 0.55), 0.0, 0.78);
            emission = crack * 1.15;
            maxAlpha = 0.78;
        } else if (extMode == 20) {
            // lolMode 25: Killer Rabbit Organic Wet Arterial Blood Splatter (ZERO hexagons or regular polygons!)
            vec2 wp = p + vec2(lolFbm(p * 3.2) - 0.5, lolFbm(p * 3.2 + 5.7) - 0.5) * 0.36;
            float wr = length(wp);
            float nLobe = lolFbm(wp * 4.2 + vec2(1.4, -2.1));
            float mainPool = 1.0 - smoothstep(0.22, 0.62, wr + (nLobe - 0.5) * 0.55);
            // Radial directional arterial spatter streaks & scattered outer droplets
            float rayN = lolFbm(vec2(ang * 3.8, r * 2.2));
            float streaks = smoothstep(0.54, 0.74, rayN) * smoothstep(0.22, 0.42, r) * (1.0 - smoothstep(0.55, 0.95, r));
            float drops = smoothstep(0.68, 0.82, lolFbm(p * 8.5 + vec2(3.1, -1.7))) * (1.0 - smoothstep(0.32, 0.94, r));
            float blood = clamp(mainPool + streaks * 0.85 + drops * 0.95, 0.0, 1.0);
            float wetRim = smoothstep(0.25, 0.65, blood) * (1.0 - smoothstep(0.68, 0.98, blood));
            float gloss = smoothstep(0.64, 0.86, lolFbm(p * 6.5 + vec2(0.8, 1.2))) * blood;
            vec3 darkClot = vec3(0.24, 0.015, 0.03);
            vec3 arterial = mix(vec3(0.62, 0.03, 0.07), skillColor.rgb * 1.15, nLobe);
            vec3 wetShine = vec3(1.0, 0.42, 0.46);
            tint = mix(darkClot, arterial, clamp(0.45 + 0.55 * nLobe, 0.0, 1.0));
            tint = mix(tint, wetShine, clamp(wetRim * 0.35 + gloss * 0.42, 0.0, 0.75));
            mask = clamp(blood * uvBoxFade * 0.94, 0.0, 0.94);
            emission = 0.06 + gloss * 0.28;
            maxAlpha = 0.92;
        } else {
            // lolMode 26: Husk Realistic Wind-Blown Desert Sand Sheets & Swirling Dune Grains!
            vec2 flow = vec2(time * 0.62, -time * 0.38);
            float n1 = lolFbm(p * 3.2 + flow);
            float n2 = lolFbm(p * 7.8 + flow * 1.65 + vec2(n1 * 1.4, -n1 * 0.9));
            float ripple = 0.5 + 0.5 * sin((p.x * 5.5 + p.y * 3.2) + n1 * 4.5 - time * 3.4);
            float grain = smoothstep(0.62, 0.88, lolFbm(p * 16.0 + flow * 2.4));
            float edge = (1.0 - smoothstep(0.38, 0.96, r + (n1 - 0.5) * 0.44)) * uvBoxFade;
            vec3 shadeSand = vec3(0.42, 0.28, 0.13);
            vec3 duneGold = mix(skillColor.rgb * 0.95, vec3(0.95, 0.80, 0.52), ripple * 0.65 + n2 * 0.35);
            vec3 blownGrit = vec3(1.0, 0.92, 0.72);
            tint = mix(shadeSand, duneGold, clamp(0.38 + 0.46 * n1 + 0.26 * ripple, 0.0, 1.0));
            tint = mix(tint, blownGrit, grain * 0.55);
            mask = clamp(edge * (0.44 + 0.34 * n2 + 0.22 * ripple + 0.18 * grain), 0.0, 0.84);
            emission = 0.08 + grain * 0.35 + ripple * 0.12;
            maxAlpha = 0.82;
        }
        if (extMode != 5) mask *= uvBoxFade;
    } else if (skillUv.y >= 63.5) {
        // PageSkillDecals clips the mesh to the true footprint and samples ground height.
        // These coordinates describe its local painting, including cropped cells and rotated lanes.
        int code = int(floor((skillUv.y-64.0+.001)*.5));
        bool warning = (code % 2) == 1;
        int pattern = code / 2;
        float phase = floor((skillUv.x+.001)*.5);
        vec2 uv = clamp(vec2(skillUv.x-phase*2.0, skillUv.y-float(64+2*code)), 0.0, 1.0);
        float progress = phase/255.0;
        float radial = length(uv*2.0-1.0);
        float wave = 1.0-smoothstep(.014,.095,abs(radial-(.06+progress*1.08)));
        float ink = pageGrain(pattern,uv,time,progress);
        mask = warning ? .14+.38*ink+.30*wave : .18+.62*ink+.54*wave;
        emission = warning ? .88 : 1.22;
        warp = vec2(0.0); refraction = 0.0;
    } else if (skillUv.y >= 61.5) {
        vec2 p = vec2(skillUv.x,skillUv.y-62.0)*2.0-1.0;
        float d = dot(p,p);
        mask = (1.0-smoothstep(.38,1.0,d))*exp(-1.75*d);
        emission = 0.0; refraction = 0.0; warp = vec2(0.0); maxAlpha = .60;
    } else if (skillUv.y >= 59.5) {
        float across = skillUv.x;
        float aa = clamp(fwidth(across), .030, .25);
        // Edges are authored strips on the exact shape, with a crisp glowing exterior.
        float rim = smoothstep(0.0,aa,across)*(1.0-smoothstep(.68,1.0,across));
        mask = .96*rim; emission = 1.24;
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
            float glint = .5+.5*cos(uv.x*6.0+uv.y*5.0-time*1.6);
            mask = .86+.14*glint; emission = .48; refraction = .35;
            warp = vec2(sin(uv.y*5.0+time*.9), cos(uv.x*5.0-time*.85));
        } else if (material == 3) {
            float grain = .5+.5*sin(uv.x*11.0+time*.9)*cos(uv.y*8.0-time*1.1);
            float dist = length(uv*2.0-1.0);
            mask = (1.0-smoothstep(.28,1.36,dist))*(.74+.26*grain);
            emission = .32; maxAlpha = .72;
        } else {
            float travel = .5+.5*cos(uv.y*9.0-uv.x*3.0-time*(material == 2 ? 3.8 : 2.1));
            mask = .78+.22*travel;
            emission = mix(1.02, material == 2 ? 1.46 : 1.28, travel);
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
    } else if (skillUv.y >= 19.5) {
        // LOL-grade stylized-realistic procedural VFX materials (v = 20..29, 5 modes x 2):
        // mode 0 (20..21): Organic FBM-feathered charred soot + glowing Voronoi fissure cracks (Viktor laser gouge / Infernal Rift)
        // mode 1 (22..23): Volumetric plasma laser beam (blinding white core + scrolling streak noise + soft outer bloom)
        // mode 2 (24..25): Realistic curling ocean wave & frothy seafoam (caustics + depth gradient + refraction)
        // mode 3 (26..27): Deep atmospheric fog / bubbling toxic mire / organic meadow mist (domain-warped FBM)
        // mode 4 (28..29): Ancient weathered stone-brick masonry with pulsing cyan runic cracks & central diamond rune
        int lolMode = int(floor((skillUv.y - 20.0 + 0.001) * 0.5));
        vec2 uv = vec2(skillUv.x, clamp(skillUv.y - float(20 + lolMode * 2), 0.0, 1.0));
        warp = vec2(0.0);
        refraction = 0.0;
        if (lolMode == 0) {
            // u = radial/cross distance (0 core -> 1 outer edge), v = along/angular coord
            vec2 p = vec2(uv.x * 3.8, uv.y * 5.2);
            float n = lolFbm(p + vec2(0.0, time * 0.14));
            float nFine = lolFbm(p * 2.4 - vec2(time * 0.08, 0.0));
            // Organic eroded outer boundary (ZERO hard geometric edge!)
            float eroded = uv.x + (n - 0.5) * 0.44 + (nFine - 0.5) * 0.16;
            float sootMask = 1.0 - smoothstep(0.42, 0.98, eroded);
            // Deep jagged Voronoi cracks warped by FBM noise
            vec2 crackCoord = p * 1.45 + vec2(n * 1.35, nFine * 1.15);
            float vEdge = lolVoronoiEdge(crackCoord);
            float crackCore = 1.0 - smoothstep(0.015, 0.095, vEdge);
            float crackGlow = 1.0 - smoothstep(0.04, 0.24, vEdge);
            float coreBias = 1.0 - smoothstep(0.10, 0.88, uv.x);
            float hot = crackCore * (0.55 + 0.45 * coreBias) * (0.82 + 0.18 * sin(time * 3.6 + n * 6.28));
            float emberHalo = crackGlow * (0.35 + 0.65 * coreBias);
            // Dark scorched charcoal soot base + vibrant skill-tinted crack glow + white-hot inner seam!
            vec3 sootCol = mix(vec3(0.04, 0.035, 0.04), skillColor.rgb * 0.22, nFine * 0.55);
            vec3 hotCol = mix(skillColor.rgb * 1.35, vec3(1.0, 0.96, 0.84), smoothstep(0.45, 0.92, hot));
            tint = mix(sootCol, hotCol, clamp(emberHalo * 0.65 + hot * 0.95, 0.0, 1.0));
            mask = clamp(sootMask * (0.68 + 0.32 * n) + hot * 0.75, 0.0, 1.0) * smoothstep(1.04, 0.86, eroded);
            emission = clamp(hot * 1.85 + emberHalo * 0.55, 0.0, 1.95);
            maxAlpha = 0.94;
        } else if (lolMode == 1) {
            // u = 0..1 across beam width (0.5 = center), v = 0..1 along beam length
            float dist = abs(uv.x - 0.5) * 2.0;
            float streakA = lolFbm(vec2(uv.x * 5.5, uv.y * 8.0 - time * 8.5));
            float streakB = lolFbm(vec2(uv.x * 9.0 + 3.1, uv.y * 14.0 - time * 13.5));
            float energy = 0.55 + 0.45 * mix(streakA, streakB, 0.45);
            float core = pow(max(0.0, 1.0 - dist), 4.2);
            float body = pow(max(0.0, 1.0 - dist), 1.45);
            float muzzle = exp(-uv.y * 5.5) * 0.55;
            float endTaper = smoothstep(1.0, 0.90, uv.y) * smoothstep(0.0, 0.03, uv.y);
            tint = mix(skillColor.rgb * 1.15, vec3(1.0, 0.98, 0.94), clamp(core * 1.25 + muzzle * core, 0.0, 1.0));
            mask = clamp((body * energy * 1.18 + core * 0.95 + muzzle * body) * endTaper, 0.0, 1.0);
            emission = 1.25 + core * 1.15 + muzzle * 0.6;
            warp = vec2(0.0, (streakA - 0.5) * 1.4);
            refraction = 0.35 * (1.0 - core);
            maxAlpha = 0.98;
        } else if (lolMode == 2) {
            // Realistic curling ocean wave & foam lace: u = across width, v = 0 trough -> 1 crest lip
            vec2 flowUv = vec2(uv.x * 4.5, uv.y * 3.8 - time * 2.2);
            float n1 = lolFbm(flowUv);
            float n2 = lolFbm(flowUv * 2.1 + vec2(n1 * 1.4, -time * 1.3));
            float caustics = 1.0 - smoothstep(0.04, 0.22, lolVoronoiEdge(flowUv * 1.35 + n1 * 0.9));
            float crestBias = smoothstep(0.45, 0.92, uv.y + (n1 - 0.5) * 0.28);
            float foamWeb = smoothstep(0.44, 0.66, n2 * 0.72 + caustics * 0.48 + crestBias * 0.65);
            vec3 deepCol = skillColor.rgb * 0.42 + vec3(0.01, 0.08, 0.14);
            vec3 midCol = mix(deepCol, skillColor.rgb * 1.15, smoothstep(0.08, 0.72, uv.y + n1 * 0.22));
            tint = mix(midCol, vec3(0.92, 0.99, 1.0), clamp(foamWeb * 0.88 + caustics * 0.32, 0.0, 1.0));
            float edgeFeather = smoothstep(0.0, 0.14, uv.x) * smoothstep(1.0, 0.86, uv.x) * smoothstep(0.0, 0.12, uv.y);
            mask = clamp((0.62 + 0.38 * foamWeb + 0.18 * n1) * edgeFeather, 0.0, 1.0);
            emission = 0.24 + foamWeb * 0.52 + caustics * 0.28;
            warp = vec2(sin(flowUv.y * 5.0 + n1 * 4.0), cos(flowUv.x * 5.0 - n2 * 4.0));
            refraction = 0.75 * (1.0 - foamWeb * 0.6);
            maxAlpha = 0.93;
        } else if (lolMode == 3) {
            // Deep atmospheric fog / bubbling toxic mire / bioluminescent meadow (u = radial 0..1, v = angular)
            vec2 p = vec2(uv.x * 3.2, uv.y * 4.8);
            float w1 = lolFbm(p + vec2(time * 0.22, -time * 0.18));
            float w2 = lolFbm(p * 1.9 + vec2(w1 * 1.6 - time * 0.15, w1 * 1.2 + time * 0.12));
            float eroded = uv.x + (w1 - 0.5) * 0.42;
            float feather = 1.0 - smoothstep(0.28, 0.98, eroded);
            float wisps = smoothstep(0.28, 0.78, w2);
            float innerGlow = (1.0 - smoothstep(0.0, 0.65, uv.x)) * w2;
            vec3 darkFog = skillColor.rgb * 0.42;
            vec3 brightFog = mix(skillColor.rgb * 1.22, vec3(0.95, 1.0, 0.98), 0.25 * wisps);
            tint = mix(darkFog, brightFog, clamp(wisps * 0.8 + innerGlow * 0.45, 0.0, 1.0));
            mask = clamp(feather * (0.48 + 0.52 * wisps), 0.0, 1.0);
            emission = 0.18 + wisps * 0.48 + innerGlow * 0.35;
            refraction = 0.15;
            warp = vec2(w1 - 0.5, w2 - 0.5);
            maxAlpha = 0.84;
        } else {
            // Mode 4 (v = 28..29): Elder Guardian reef.png stone brick masonry + pulsing cyan cracks + diamond rune!
            vec2 bUv = uv * vec2(3.0, 4.0);
            float row = floor(bUv.y);
            bUv.x += mod(row, 2.0) * 0.5;
            vec2 cell = fract(bUv);
            float mortarX = min(cell.x, 1.0 - cell.x);
            float mortarY = min(cell.y, 1.0 - cell.y);
            float mortar = 1.0 - smoothstep(0.035, 0.095, min(mortarX, mortarY));
            float grain = lolFbm(uv * 11.0 + vec2(row * 1.7, 0.0));
            float crackNoise = lolVoronoiEdge(uv * 4.2 + vec2(grain * 0.55));
            float crack = 1.0 - smoothstep(0.02, 0.11, crackNoise);
            // Central diamond rune matching elder_guardian/reef.png!
            vec2 c = abs(uv - vec2(0.5));
            float diamondDist = abs((c.x + c.y) - 0.24);
            float diamond = (1.0 - smoothstep(0.015, 0.065, diamondDist)) * smoothstep(0.32, 0.24, c.x + c.y);
            float centerCross = (1.0 - smoothstep(0.012, 0.035, min(c.x, c.y))) * (1.0 - smoothstep(0.08, 0.12, max(c.x, c.y)));
            float pulse = 0.78 + 0.22 * sin(time * 2.8 + uv.y * 4.0);
            float glowMask = clamp((crack * 0.85 + mortar * 0.38 * smoothstep(0.45, 0.85, grain) + diamond * 1.15 + centerCross * 1.1) * pulse, 0.0, 1.25);
            // Weathered ancient warm-gray sandstone brick + dark mortar + vivid cyan-white rune energy!
            vec3 stoneBase = mix(vec3(0.44, 0.43, 0.36), vec3(0.66, 0.63, 0.52), grain);
            stoneBase = mix(stoneBase, vec3(0.14, 0.19, 0.20), mortar * 0.85);
            vec3 runeCol = mix(vec3(0.12, 0.90, 0.98), vec3(0.88, 1.0, 1.0), smoothstep(0.55, 1.05, glowMask));
            tint = mix(stoneBase, runeCol, clamp(glowMask, 0.0, 1.0));
            mask = 0.96;
            emission = glowMask * 1.45;
            maxAlpha = 0.98;
        }
    } else if (skillUv.y >= 17.5) {
        // Stylized shimmering blade/trail/spear filament with seamless Perlin noise scroll & HDR core.
        float v = skillUv.y - 18.0;
        float n = texture(NoiseSampler, vec2(skillUv.x * 1.4 - time * 1.6, v * 1.8 - time * 2.6)).r;
        float filament = 0.5 + 0.5 * cos(6.283185 * (v * 2.6 - time * 4.2 + n * 0.45));
        float erode = skillColor.a < 0.55 ? smoothstep((0.55 - skillColor.a) * 1.35, (0.55 - skillColor.a) * 1.35 + 0.18, n) : 1.0;
        mask = (0.52 + 0.48 * filament) * (0.65 + 0.35 * n) * erode;
        tint = mix(tint, mix(tint * 1.25, vec3(1.0), 0.32), filament * 0.65);
        emission = 1.55; refraction = 0.0; warp = vec2(0.0);
    } else if (skillUv.y >= 7.5) {
        // Native faces carry a material tag outside the legacy ribbon/decal UV ranges.
        float material = floor((skillUv.y - 8.0 + 0.001) / 2.0);
        vec2 uv = vec2(skillUv.x, skillUv.y - (8.0 + material * 2.0));
        float nScroll = texture(NoiseSampler, uv * 1.6 + vec2(time * 0.35, -time * 0.85)).r;
        float nDetail = texture(NoiseSampler, uv * 3.1 + vec2(-time * 0.25, time * 0.55)).r;
        float edgeV = smoothstep(0.0, 0.12, uv.y) * smoothstep(1.0, 0.88, uv.y);
        float erodeAmt = clamp((0.52 - skillColor.a) * 1.45, 0.0, 0.88);
        float dissolve = erodeAmt > 0.01 ? smoothstep(erodeAmt, erodeAmt + 0.18, nScroll) : 1.0;
        warp = vec2((nScroll - 0.5) * 1.6, (nDetail - 0.5) * 1.6);
        mask = 1.0;
        if (material < 0.5) {
            emission = 0.06;
            refraction = 0.0;
        } else if (material < 1.5) {
            mask = (0.82 + 0.18 * nScroll) * dissolve;
            emission = 0.28 + 0.15 * nDetail;
            refraction = 1.3;
        } else if (material < 2.5) {
            // Stylized energy surface: scrolling Perlin streaks, soft V-taper, glowing erosion rim
            float streak = 0.60 + 0.40 * smoothstep(0.25, 0.85, nScroll * 0.65 + nDetail * 0.35);
            float rimGlow = erodeAmt > 0.01 ? (1.0 - smoothstep(erodeAmt, erodeAmt + 0.24, nScroll)) * dissolve : 0.0;
            mask = streak * mix(1.0, edgeV, 0.55) * dissolve;
            tint = mix(tint, vec3(1.0), clamp(0.22 * nDetail + 0.45 * rimGlow, 0.0, 0.72));
            emission = 1.32 + 0.45 * rimGlow;
            refraction = 0.28;
        } else if (material < 3.5) {
            vec2 p = uv * 2.0 - 1.0;
            float radial = length(p) + (nScroll - 0.5) * 0.32;
            mask = (1.0 - smoothstep(0.32, 1.15, radial)) * (0.55 + 0.45 * nDetail) * dissolve;
            emission = 0.06;
            refraction = 0.18;
        } else {
            // Stylized runic energy with crisp Perlin erosion and HDR shimmer
            float shimmer = 0.72 + 0.28 * nDetail;
            mask = shimmer * dissolve;
            tint = mix(tint, vec3(1.0), 0.18 * nDetail);
            emission = 1.08;
            refraction = 0.12;
        }
    } else if (skillUv.y > 1.5) {
        vec2 p = skillUv - vec2(3.0);
        float radius = length(p);
        float n = texture(NoiseSampler, p * 0.65 + vec2(time * 0.18, -time * 0.14)).r;
        float erodeAmt = clamp((0.48 - skillColor.a) * 1.5, 0.0, 0.85);
        float dissolve = erodeAmt > 0.01 ? smoothstep(erodeAmt, erodeAmt + 0.18, n) : 1.0;
        float softFill = (1.0 - smoothstep(0.30, 0.96, radius + (n - 0.5) * 0.36)) * (0.25 + 0.45 * n);
        float pulse = (1.0 - smoothstep(0.02, 0.10, abs(radius - fract(time * 0.55) * 0.88))) * (1.0 - fract(time * 0.55)) * 0.45;
        mask = clamp((softFill + pulse) * dissolve, 0.0, 0.78);
        warp = p / max(radius, 0.001) * (n - 0.5) * 0.6;
    } else {
        // Stylized scrolling ribbon with soft U/V edges & Perlin streak breakup (zero boxy caps)
        float edgeV = sin(clamp(skillUv.y, 0.0, 1.0) * 3.14159265);
        float n = texture(NoiseSampler, vec2(skillUv.x * 1.8 - time * 2.8, skillUv.y * 1.4)).r;
        float erodeAmt = clamp((0.50 - skillColor.a) * 1.4, 0.0, 0.85);
        float dissolve = erodeAmt > 0.01 ? smoothstep(erodeAmt, erodeAmt + 0.16, n) : 1.0;
        float streak = 0.55 + 0.45 * smoothstep(0.20, 0.85, n);
        mask = pow(max(edgeV, 0.0), 0.72) * streak * dissolve;
        tint = mix(tint, vec3(1.0), 0.25 * pow(max(edgeV, 0.0), 2.5) * n);
        emission = 1.25;
        warp = vec2((n - 0.5) * 1.2, (edgeV - 0.5) * 0.8);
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
