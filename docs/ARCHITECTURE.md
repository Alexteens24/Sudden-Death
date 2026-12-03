# SuddenDeath 3.0 Architecture

This document describes the `3.0.0-alpha` core rewrite. The plugin keeps the
same user-facing features and on-disk config layout while moving hot paths onto
a small set of shared services.

Compatibility: built against the Paper 1.21.11 API (`api-version: '1.21.11'`),
Java 21+. ProtocolLib must include 1.21.11 support (5.4.0 is too old; a
5.5.0-SNAPSHOT dev build is required). WorldGuard remains optional.

## Package overview (new code)

```
org.nguyendevs.suddendeath.core
├── settings/SettingsService      Immutable per-feature snapshot (world ids + flattened modifier values)
├── settings/FeatureConfig        Per-feature immutable config object
├── text/TextService              Legacy/hex -> MiniMessage rendering with bounded Component cache
├── schedule/TickDirector         Single 1-tick heartbeat dispatching all registered periodic tickers
├── schedule/EffectQueue          Bounded (512) effect steps driven by the heartbeat, 1.5 ms/tick budget, TTL termination
├── track/EntityRegistry          UUID index of living entities by EntityType, kept in sync via spawn/load/death/remove events
└── migrate/MigrationService      config-version stamping + backup before migration
```

The `Feature` enum stays as the registry anchor (dense ordinals, `valueOf` in
commands, cooldown keys) but no longer performs configuration I/O on hot paths:
`isEnabled`, `getDouble`, `getBoolean` and `getString` read the `SettingsService`
snapshot (O(1) set/map lookups) and only fall back to YAML when the snapshot is
not loaded yet (unit tests, early bootstrap).

## Hot-path contracts

| Call | Before | After |
|---|---|---|
| `Feature.isEnabled(World)` | `getStringList()` + linear scan per call | `Set<UUID>.contains(world.getUID())` |
| `Feature.getDouble(path)` | YAML traversal per call | `Map<String,Object>.get(path)` per call |
| `Utils.color(str)` | 4 regex passes + MiniMessage parse per call | `TextService` cache hit (2048 entries) |
| `Utils.msg(path)` | YAML traversal per message | raw-string cache, cleared on `/sds reload` |
| `ClaimManager.isClaimed(loc)` | `Class.forName` + `getMethod` reflection per call | reflection resolved at startup, result cached per chunk (TTL 2s, max 8192) |
| WorldGuard flag checks | region query per check | queries that return an empty `ApplicableRegionSet` are cached per chunk (TTL 2s, max 8192) |
| `CustomMobs` spawn | YAML read + map rebuild per spawn | precomputed weighted `SpawnTable` per `EntityType`; equipment/effects pre-parsed and cloned on apply |
| Blood screen | 1-tick border rebuild per player | 4-tick render, one `WorldBorder` instance per player, decay `coefficient^4` |
| `PlayerData` | static `HashMap<UUID,PlayerData>` holding `Player` refs; entries never removed | `ConcurrentHashMap`, UUID-only, saved + removed on quit |
| `FeatureManager.reloadFeatures` | `updateConfig()` twice per feature | once |
| Mob ability loops | `world.getEntitiesByClass(X)` full-world scan per ticker | `EntityRegistry.forEach(type, world, ...)` per-type UUID index (Witch, Guardian, Blaze, Wither Skeleton, Drowned, Evoker, Phantom, Spider, Cave Spider, Skeleton family, Breeze, Zombie family) |
| Admin GUI animation | `getStringList()` YAML read per animated slot every 15 t | `Feature.isEnabled(world)` against the `SettingsService` snapshot |
| GUI listeners | `CrafterInventory` registered per-session HIGHEST click/drag/move/close/drop listeners | single `GuiListener` router: holder dispatch for `PluginInventory` GUIs and crafter sessions, UUID session map for secure-item drops |
| Meteor fake blocks | one `BLOCK_CHANGE` packet per voxel per player every 2 t, full set re-sent each render | packed-long position sets, deltas only, batched as `MULTI_BLOCK_CHANGE` per chunk section per player (per-block fallback flips on permanently if the server rejects the batch) |
| Meteor impact | synchronous pre-scan of every sphere volume (~500 k block reads) + 3 spheres/tick + one-shot post sweep (~300 k reads) | pre-scan folded into the animated excavation; resumable per-sphere and per-column sweeps with per-tick budgets (2,048 ops excavation, 64/128/32 columns veg/scorch/float) on `EffectQueue`; unloaded chunks skipped |
| Crater store | `Map<Location, Material>` keys, global 65,536 cap never released | packed-long keys (x/z 26 bit, y 12 bit), cap counter released on recovery completion/unload, recovery on `TickDirector` (20 t, ≤32 blocks/run, chunk guards) |

## Scheduling

`TickDirector` runs exactly one repeating task
(`runTaskTimer(plugin, 1L, 1L)`) and keeps period buckets with offsets.
`AbstractFeature.registerTicker(period, action)` registers into it and
unregisters on feature shutdown. The tick director stops before feature
shutdown so no ticker fires during disable.

All steady-state loops were moved onto the director: player survival loops
(Bleeding, Infection, Hunger Nausea at 60 t), Whispers waves (100 t), Zombie
Break Block maintenance (10 t), and the world-event roll in `EventManager`
(80 t). `WorldEventHandler` subclasses (Blood Moon, Thunderstorm, Meteor Rain)
also register their periodic `run()` on the director through a
`TickDirector.Registration` and unregister it in `close()`; `EventManager`
closes every active handler in `shutdown()` on plugin disable.

Short-lived per-action visuals run through `EffectQueue`: bounded at 512
effects, 1.5 ms/tick budget with deferral, TTL termination, and deferred
scheduling so an effect can start another effect (Wither MachineGun volleys,
Whispers ambush pull). The converted set covers every hostile-mob ability
animation (Ender Power spiral, Witch Scrolls orbit, Abyssal Vortex, Spider web
projectiles, Skeleton grenade/arrows/fireball/frost curse, Wither Rush,
Trident's Wrath, Undead Gunners, Homing Flame Barrage, Phantom Blade, Immortal
Evoker, Wither MachineGun), world visuals (Thunderstorm channel, Dangerous Coal
fuse, Fall Stun dust), player effects (Electricity Shock, Stray Frost), the
Whispers husk rise, and the Zombie Break Block animation whose handles are
stored in `activeBreakingTasks`. Meteor flight, crater excavation and the
post-crater vegetation/scorch/floating-block sweeps also run as `EffectQueue`
effects with per-tick op budgets; crater terrain recovery registers on the
`TickDirector` and unregisters itself when the crater is fully restored. No
feature schedules its own repeating task any more: the only `runTaskTimer`
calls left are the `TickDirector` heartbeat and one async 200-tick memory-prune
job in `ZombieBreakBlockFeature`. The admin GUI visual animation also runs on
the director's 15-tick bucket and unregisters when the GUI closes.

## Player data

`Player/PlayerData` is now UUID-keyed and holds no `Player`/`OfflinePlayer`
references. `PlayerData.setup(player)` loads `userdata/<uuid>.yml` on join;
`PlayerData.unload(player)` saves the file, removes the map entry and clears
the pending bleeding expiry. The bleeding auto-stop is a timestamp
(`bleedingExpiresAt`) evaluated by the existing 60 t bleeding loop, so no
per-player task is ever created. `setInfected(false)` resolves the online
player via `Bukkit.getPlayer(uuid)` to remove nausea.

## Custom mobs

`Features/CustomMobs.reload()` compiles every living `EntityType`'s config into
a `SpawnTable` (cumulative weights, including the `DEFAULT_KEY` entry that
represents "no custom mob"). The spawn handler only performs two map lookups and
a weighted roll. `/sdmob spawn` still uses the static
`applyCustomMobProperties(entity, config, id)` entry point, which compiles the
section on demand.

## Configuration & migration

`config.yml` now carries `config-version: 2`. `MigrationService` runs before
`ConfigurationManager` initializes: when the key is missing it copies
`config.yml`, `language/` and `modifiers/` into
`plugins/SuddenDeath/backup/v1-<timestamp>/` (3 newest kept), then stamps the
version with an atomic write. On failure the backup is restored and the old
config stays usable. Reading a v1 file directly is still supported, and the
legacy 2.3.2 jar ignores the new key, so downgrades are safe.

## Porting status

Done in this milestone:

- Core services: `SettingsService`, `TextService`, `TickDirector`, `EffectQueue`, `MigrationService`, `EntityRegistry`.
- Hot paths: feature settings reads, message/color rendering, claim + WorldGuard
  queries, custom mob spawning, blood screen rendering, mob ability loops,
  GUI animation enablement checks, Meteor fake-block packets.
- Scheduling: every steady-state periodic loop (feature tickers, world-event
  roll, event handlers) runs on the single `TickDirector` heartbeat.
- Lifecycle: player data leak, quit cleanups (`Whispers`, `ArmorPiercing`,
  `PhysicEnderPearl`), single WorldGuard manager instance, reload pipeline,
  main-thread application of `StatEditor` chat input, event handler shutdown on
  disable.
- GUI: single `GuiListener` router for every inventory click/drag/move/close
  event plus secure-item drops, GUI animation on `TickDirector`,
  `/sds debug timings|hooks|counts`, `MessageKeyCompletenessTest` guarding
  `messages.yml` against missing keys.
- Bug register in `docs/BUGFIXES.md` (32 entries) is fully applied.

Still on the roadmap (from the approved plan):
- `MeteorRain` redesign done: flight and impact run on `EffectQueue` with
  per-tick budgets, fake blocks are batched per chunk section, and the crater
  store is packed and capped at 65,536 restored blocks with a released counter.
- `WorldEventService` replacing `EventManager`; `EventManager` already
  reconciles on reload without re-rolling events and closes handlers on
  disable, so only the class rename/relocation remains.
- GUI residuals: fold `StatEditor` into a central `ChatInputSession`, and move
  the remaining inline command texts into `messages.yml` (key completeness is
  already test-guarded).
- Final legacy removal (`ConfigFile`, `ClaimManager` bridge, `EventManager`).
