#version 330

layout(std140) uniform VfxParams {
    vec4 uTimeDissolveHdr;    // x = uTime, y = uDissolve, z = uDissolveSoftness, w = uHdrMultiplier
    vec4 uUvScroll;           // xy = MainTex scroll speed, zw = NoiseTex scroll speed
    vec4 uUvTilingEdgeFade;   // xy = uUvTiling, zw = uEdgeFade (U, V)
    vec4 uFlags;              // x = colorTexMode (0 = grayscale .r, 1 = RGBA), y = radialSoftEdge, z = erodeRimGlow, w = reserved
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
    float mainMask = mix(mainTex.r, mainTex.a, uFlags.x);

    // 2. Sample Noise Texture for Erosion / Dissolve
    vec2 noiseUv = texCoord0 * uUvTiling + uUvScroll.zw * uTime;
    float noiseVal = texture(Sampler1, noiseUv).r;

    // 3. Compute Dissolve Mask (0.0 = solid, 1.0 = fully eroded)
    float dissolveMask = uDissolve <= 0.0001
        ? 1.0
        : smoothstep(uDissolve, uDissolve + uDissolveSoftness, noiseVal);

    // 4. Compute Soft Edge Mask (prevents hard rectangular/cylinder cutoffs)
    float fadeU = uEdgeFade.x > 0.0001
        ? smoothstep(0.0, uEdgeFade.x, texCoord0.x) * smoothstep(1.0, 1.0 - uEdgeFade.x, texCoord0.x)
        : 1.0;
    float fadeV = uEdgeFade.y > 0.0001
        ? smoothstep(0.0, uEdgeFade.y, texCoord0.y) * smoothstep(1.0, 1.0 - uEdgeFade.y, texCoord0.y)
        : 1.0;
    float edgeMask = fadeU * fadeV;

    if (uFlags.y > 0.0001) {
        float radial = length((texCoord0 - vec2(0.5)) * 2.0);
        edgeMask *= 1.0 - smoothstep(max(0.0, 1.0 - uFlags.y), 1.0, radial);
    }

    // 5. Final Alpha & HDR Color
    float finalAlpha = clamp(mainMask * dissolveMask * edgeMask * vertexColor.a, 0.0, 1.0);
    if (finalAlpha < 0.005) discard;

    vec3 baseRgb = mix(vertexColor.rgb, vertexColor.rgb * mainTex.rgb, uFlags.x);
    float erodeRim = uDissolve > 0.01 && uFlags.z > 0.001
        ? (1.0 - smoothstep(uDissolve, uDissolve + uDissolveSoftness * 1.45, noiseVal)) * dissolveMask * uFlags.z
        : 0.0;
    vec3 finalRgb = baseRgb * uHdrMultiplier + mix(baseRgb, vec3(1.0), 0.55) * erodeRim;

#ifdef VFX_ADDITIVE_PASS
    // BlendFunction.ADDITIVE uses (ONE, ONE); pre-multiplying by finalAlpha yields exact (SRC_ALPHA, ONE).
    fragColor = vec4(finalRgb * finalAlpha, finalAlpha);
#else
    fragColor = vec4(finalRgb, finalAlpha);
#endif
}
