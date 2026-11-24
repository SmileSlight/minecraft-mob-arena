package dev.mobarena.combat.api.vfx;

import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;

public interface ModelRenderer {
    Registration emit(VfxCue cue, LifecycleScope scope);
    void clearScope(String scopeId);
    void tick(long tick);
}
