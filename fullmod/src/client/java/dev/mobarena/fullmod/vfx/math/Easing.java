package dev.mobarena.fullmod.vfx.math;

/** Easing functions for VFX timing curves (anticipation, snap impact, dissipation). */
public enum Easing {
    LINEAR {
        @Override
        public float apply(float t) {
            return clamp01(t);
        }
    },
    SMOOTHSTEP {
        @Override
        public float apply(float t) {
            float x = clamp01(t);
            return x * x * (3.0F - 2.0F * x);
        }
    },
    EASE_IN_QUAD {
        @Override
        public float apply(float t) {
            float x = clamp01(t);
            return x * x;
        }
    },
    EASE_OUT_QUAD {
        @Override
        public float apply(float t) {
            float x = clamp01(t);
            return 1.0F - (1.0F - x) * (1.0F - x);
        }
    },
    EASE_IN_OUT_QUAD {
        @Override
        public float apply(float t) {
            float x = clamp01(t);
            return x < 0.5F ? 2.0F * x * x : 1.0F - (float) Math.pow(-2.0F * x + 2.0F, 2) * 0.5F;
        }
    },
    EASE_IN_CUBIC {
        @Override
        public float apply(float t) {
            float x = clamp01(t);
            return x * x * x;
        }
    },
    EASE_OUT_CUBIC {
        @Override
        public float apply(float t) {
            float x = 1.0F - clamp01(t);
            return 1.0F - x * x * x;
        }
    },
    EASE_IN_OUT_CUBIC {
        @Override
        public float apply(float t) {
            float x = clamp01(t);
            return x < 0.5F ? 4.0F * x * x * x : 1.0F - (float) Math.pow(-2.0F * x + 2.0F, 3) * 0.5F;
        }
    },
    EASE_IN_EXPO {
        @Override
        public float apply(float t) {
            float x = clamp01(t);
            return x <= 0.0F ? 0.0F : (float) Math.pow(2.0, 10.0 * x - 10.0);
        }
    },
    EASE_OUT_EXPO {
        @Override
        public float apply(float t) {
            float x = clamp01(t);
            return x >= 1.0F ? 1.0F : 1.0F - (float) Math.pow(2.0, -10.0 * x);
        }
    },
    EASE_OUT_BACK {
        @Override
        public float apply(float t) {
            float x = clamp01(t) - 1.0F;
            float c1 = 1.70158F;
            float c3 = c1 + 1.0F;
            return 1.0F + c3 * x * x * x + c1 * x * x;
        }
    };

    public abstract float apply(float t);

    public static float clamp01(float t) {
        return t <= 0.0F ? 0.0F : Math.min(t, 1.0F);
    }
}
