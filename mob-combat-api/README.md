# Combat API

Java 21 domain contracts. This module has no Paper, Bukkit, JSON, database, input,
inventory, protocol, or resource-pack dependency. Platform code translates its
own DTOs and entity references into these contracts.

- `CombatActor` identifies players, tracked summons, ordinary mobs and explicit
  training dummies without exposing entities.
- `StatKey` stays extensible. `StatModifier.MULTIPLY` uses a factor, not a percentage.
- `LifecycleScope` owns resources; `ScopeLease` checks scope identity and revision.
- `EventBus` uses scoped, ordered subscriptions. Events describe committed facts.
- `DamageRequest` and `PreparedDamage` separate calculation from irreversible commit.
- `DamageCommit.nativeObserved` acknowledges confirmed external outcomes and never
  writes native HP. `DamageCommit.owned` uses the explicit `HealthBackend` CAS.
- `SkillDefinition` describes timeline and cancellation policy independently of input.
- `VfxCue` describes semantic presentation. `ModelRenderer.emit` requires an owner scope.
- Class profiles and migration policies do not prescribe a match mode or persistence.

All mutable state is accessed through a `MainThreadGuard`. A health or resource
backend must mutate atomically and must not synchronously dispatch domain callbacks.
Prepare hooks must only change calculation; side effects belong after commit.
