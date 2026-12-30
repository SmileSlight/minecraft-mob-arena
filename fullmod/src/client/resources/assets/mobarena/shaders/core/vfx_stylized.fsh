#version 330

layout(std140) uniform VfxParams {
    vec4 uTimeDissolveHdr;    // x = uTime, y = uDissolve, z = uDissolveSoftness, w = uHdrMultiplier
    vec4 uUvScroll;           // xy = MainTex scroll speed, zw = NoiseTex scroll speed
    vec4 uUvTilingEdgeFade;   // xy = uUvTiling, zw = uEdgeFade (U, V)
    vec4 uFlags;              // x = colorTexMode, y = radialSoftEdge, z = erodeRimGlow, w = ramp highlight threshold (0 disables ramp)
    vec4 uRampShadow;         // rgb = shadow, w = maskGain - 1 (zero keeps the original mask)
    vec4 uRampBody;
    vec4 uRampHighlight;
};

uniform sampler2D Sampler0; // MainTex
uniform sampler2D Sampler1; // NoiseTex

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    float uTime = uTimeDissolveHdr.x;
    float uDissolve = uTimeDissolveHdr.y;
    float uDissolveSoftness = max(uTimeDissolveHdr.z, 0.001);
    float uHdrMultiplier = uTimeDissolveHdr.w;
    vec2 uUvTiling = uUvTilingEdgeFade.xy;
    vec2 uEdgeFade = uUvTilingEdgeFade.zw;

    // 1. Sample Main Texture with UV Tiling & Scrolling
    vec2 mainUv = texCoord0 * uUvTiling + uUvScroll.xy * uTime;
    vec4 mainTex = texture(Sampler0, mainUv);
    bool useRamp = uFlags.w > 0.0;
    float rawMask = useRamp ? (uFlags.x < 0.0 ? 1.0 - mainTex.r : mainTex.r) : mix(mainTex.r, mainTex.a, uFlags.x);
    float mainMask = rawMask;
    if (useRamp && uRampShadow.w != 0.0) {
        mainMask += uRampShadow.w * rawMask * (1.0 - rawMask);
    }

    // 2. Sample Noise Texture for Erosion / Dissolve
    vec2 noiseUv = texCoord0 * uUvTiling + uUvScroll.zw * uTime;
    float noiseVal = texture(Sampler1, noiseUv).r;

    // 3. Compute Dissolve Mask (0.0 = solid, 1.0 = fully eroded)
    float dissolveMask = uDissolve <= 0.0001
        ? 1.0
        : smoothstep(uDissolve, uDissolve + uDissolveSoftness, noiseVal);

    // 4. Compute Soft Edge Mask (prevents hard rectangular/cylinder cutoffs)
    float fadeU = uEdgeFade.x > 0.0001
        ? smoothstep(0.0, uEdgeFade.x, texCoord0.x) * (1.0 - smoothstep(1.0 - uEdgeFade.x, 1.0, texCoord0.x))
        : 1.0;
    float fadeV = uEdgeFade.y > 0.0001
        ? smoothstep(0.0, uEdgeFade.y, texCoord0.y) * (1.0 - smoothstep(1.0 - uEdgeFade.y, 1.0, texCoord0.y))
        : 1.0;
    float edgeMask = fadeU * fadeV;

    if (uFlags.y > 0.0001) {
        float radial = length((texCoord0 - vec2(0.5)) * 2.0);
        edgeMask *= 1.0 - smoothstep(max(0.0, 1.0 - uFlags.y), 1.0, radial);
    }

    // 5. Opacity is independent of the ramp's color.
    float finalAlpha = clamp(mainMask * dissolveMask * edgeMask * vertexColor.a, 0.0, 1.0);
    if (finalAlpha < 0.005) discard;

    vec3 finalRgb;
    if (useRamp) {
        // Even a solid white mask needs a noise peak to reach the highlight.
        float tone = 0.70 * mainMask + 0.30 * noiseVal;
        finalRgb = mix(uRampShadow.rgb, uRampBody.rgb, smoothstep(0.42, 0.80, tone));
        if (uFlags.w < 1.0) {
            float highlightTone = 0.70 * rawMask + 0.30 * noiseVal;
            finalRgb = mix(finalRgb, uRampHighlight.rgb, smoothstep(uFlags.w, 1.0, highlightTone));
        }
    } else {
        vec3 baseRgb = mix(vertexColor.rgb, vertexColor.rgb * mainTex.rgb, uFlags.x);
        float erodeRim = uDissolve > 0.01 && uFlags.z > 0.001
            ? (1.0 - smoothstep(uDissolve, uDissolve + uDissolveSoftness * 1.45, noiseVal)) * dissolveMask * uFlags.z
            : 0.0;
        finalRgb = baseRgb * uHdrMultiplier + mix(baseRgb, vec3(1.0), 0.55) * erodeRim;
    }

#ifdef VFX_ADDITIVE_PASS
    // BlendFunction.ADDITIVE uses (ONE, ONE); pre-multiplying by finalAlpha yields exact (SRC_ALPHA, ONE).
    fragColor = vec4(finalRgb * finalAlpha, finalAlpha);
#else
    fragColor = vec4(finalRgb, finalAlpha);
#endif
}
