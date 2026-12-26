package dev.mobarena.fullmod.vfx.core;

/** Render blend state for a stylized 3D VFX layer. */
public enum VfxBlendMode {
    /** (SRC_ALPHA, ONE) additive glow for bright cores, energy beams, sparks, impact flashes. */
    ADDITIVE,
    /** (SRC_ALPHA, ONE_MINUS_SRC_ALPHA) standard alpha blend for dark underlays, decals, smoke, shadows. */
    ALPHA_BLEND
}
