package dev.mobarena.combat.engine.advancement;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.advancement.ClassProfile;
import dev.mobarena.combat.api.stat.SourceKey;
import java.util.Objects;

public final class ClassState {
    private final MainThreadGuard guard;
    private ClassProfile profile;
    private SourceKey classSource;
    private long revision;

    public ClassState(MainThreadGuard guard, ClassProfile profile, SourceKey classSource) {
        this.guard = Objects.requireNonNull(guard, "guard");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.classSource = Objects.requireNonNull(classSource, "classSource");
    }

    public ClassProfile profile() { guard.check(); return profile; }
    public SourceKey classSource() { guard.check(); return classSource; }
    public long revision() { guard.check(); return revision; }

    void commit(ClassProfile profile, SourceKey source) {
        guard.check(); this.profile = profile; this.classSource = source; revision++;
    }
}
