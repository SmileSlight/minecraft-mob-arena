# Combat Engine

Pure Java 21 implementations of `mob-combat-api`, driven by one platform-owned tick.
The engine does not register a server scheduler, perform world queries, create
entities, load chunks, save profiles, choose teams, or award kill experience.

## Components

- `DefaultLifecycleScope`: cascading match/actor/class scopes and idempotent ownership.
- `CombatTicker`: INPUT, STATUS, PROJECTILE, SKILL, RESOURCE, PRESENTATION, CALLBACK,
  NETWORK_FLUSH. Transport flush runs last, after all same-tick pose updates.
  Registrations made during a tick start next tick. Closing a handle immediately
  suppresses a not-yet-invoked callback. Zero-delay tasks run no earlier than next tick.
- `DirtyStatBlock`: `(base + flat) * (1 + addPercent) * product(multiply)`.
  Modifiers replace by source/stat/operation. Prefix removal requires a slash boundary.
- `ScopedEventBus`: ascending priority, stable tie order, safe deferred subscriptions.
- `DamagePipeline`: validation, attack modifiers, mitigation, shield planning, health
  planning, post-damage and death. Prepare never spends shields, records hit intervals,
  or changes HP. Native-observed commit uses confirmed external results; it does not
  independently verify a server event or apply HP again. Owned commit uses a CAS backend.
  Native adapters read `PreparedDamage.minimumHealth()` and enforce that floor before
  native damage. `ENVIRONMENT` skips domain critical rolls and resistance math without
  instructing the native adapter to bypass its own mitigation.
  Class leases and actor revisions are rechecked; recursive damage is bounded to 64.
  Old-life post hooks stop after reselection, while committed fact events still publish.
  Actor scope disposal removes shield/interval/death state. Fatal facts publish once per life.
- `ShieldStack`: point shields consume by expiry then insertion order. This is not a
  replacement for the legacy timed/decaying/charge shield implementation until adapted.
- `SkillPipeline`: WINDUP, ACTIVE, RECOVERY, FINISHED/CANCELLED. Zero-length phases
  transition immediately. Cooldown/resource objects are supplied by the caller.
  Explicit cancellation can refund configured fractions; class disposal never grants refunds.
- `SweptAabb` and `VirtualProjectile`: deterministic segment contacts, wall-first ties,
  unique target hits, range/TTL and scope cleanup. An expanded AABB is a conservative
  box sweep, not an exact swept sphere or moving-target collision proof. `CollisionSpace`
  must provide loaded-world, protection-aware block and candidate queries. Geometric
  contact is not successful damage. The legacy native projectiles remain separate.
- `AdvancementTransaction`: direct-child/unlock/level validation, proportional HP,
  scoped class cleanup and slot migration. INHERIT keeps identity/rank/deadline;
  EVOLVE keeps rank and scales remaining cooldown; REPLACE refunds upgrades and keeps
  absolute remaining cooldown; UNLOCK initializes an empty/locked slot. Omitted
  class-owned slots are removed and their upgrades refunded. Rank 1 costs no upgrade point.
  Foreign modifiers are retained. The complete migration is planned before old scope cleanup.

## Ownership And Validation

One transaction service serializes advancement per actor. Cleanup callbacks must
only dispose resources, not reenter gameplay or close the actor's enclosing scope.
Backends must be atomic: rejection or failure leaves the old class intact. After an
old scope is irreversibly disposed, cleanup/observer failures are returned alongside
`committed=true`; the transaction does not pretend it can resurrect disposed resources.

Run only the pure modules from the repository root with JDK 21:

```sh
./mvnw -B -ntp -pl mob-combat-engine -am test
```

The focused tests cover domain invariants. They are not evidence of Paper loading,
client input or packet rendering, protection-plugin parity, multiplayer balance, or TPS.
The implementation uses bounded loops, but zero allocation or runtime performance
has not been demonstrated by these tests.
