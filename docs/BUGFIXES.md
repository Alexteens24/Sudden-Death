# Bug fixes in 3.0.0-alpha

Each entry lists the symptom, the fix, and the file touched. All fixes were
verified with `bash gradlew build` (unit tests included) and a live Paper
1.21.11 server: spark benchmark matrix (S1-S6), admin-command/reload/debug
smoke, a 30-minute soak with zero errors, and a WorldGuard claim retest
(deny phase: walls intact; control phase after `/rg remove`: walls broken).
See `docs/BENCHMARKS.md` for the measured numbers.

| # | Symptom | Fix | File |
|---|---|---|---|
| 1 | Sharp Knife required the Infection feature to be enabled before it could cut players (wrong gate). | Gate on `Feature.BLEEDING`. | `Features/combat/SharpKnifeFeature.java` |
| 2 | `WorldGuardManager` was constructed twice (onLoad and onEnable), leaking the first instance and its delayed tasks. | Reuse the onLoad instance; only `initialize()` in onEnable. | `SuddenDeath.java` |
| 3 | Player data never left the static map; entries held strong `Player` references after quit. Bleeding auto-stop tasks captured `Player` and could fire after logout. | UUID-keyed `ConcurrentHashMap`, no `Player` fields, save + remove + task cancel on quit. | `Player/PlayerData.java`, `Features/player/PlayerCoreFeature.java` |
| 4 | `PhysicEnderPearlFeature.allowed` grew forever when pearls never teleported (despawn, shooter logout). | Bounded TTL map (60 s) pruned every 100 ticks by `TickDirector`. | `Features/items/PhysicEnderPearlFeature.java` |
| 5 | `WhispersOfTheDesertFeature.playerWaves` kept a `WaveData` per UUID after logout. | Entry removed on `PlayerQuitEvent`. | `Features/world/WhispersOfTheDesertFeature.java` |
| 6 | `ArmorPiercingFeature.pendingDeathMessages` could keep an entry if death was bypassed. | Entry removed on quit; existing death-event cleanup kept. | `Features/mob/attributes/ArmorPiercingFeature.java` |
| 7 | `ZombieBreakBlockFeature` read entity state from async threads (`searchForNearbyPlayers` scheduled with `runTaskAsynchronously`), which is unsafe Bukkit usage. | Player search now runs on the main thread inside the existing 20-tick loop. | `Features/mob/hostile/ZombieBreakBlockFeature.java` |
| 8 | `SpigotPlugin` registered a new anonymous join listener from an async task on every update check; the `update-notify` toggle could not disable it later. | The class is a `Listener` registered once; a volatile `outdated` flag drives the join notification. | `Utils/SpigotPlugin.java` |
| 9 | `/sdmob create` printed the literal placeholder `USE_THIS_FORMAT`. | Replaced with a real format description. | `Commands/SuddenDeathMobCommand.java` |
| 10 | `/sds reload` called `Feature.updateConfig()` twice per feature and re-ran `PlayerData.setup` for online players, discarding state. | Reload configures each feature once; player data is only saved, not re-loaded. | `Managers/FeatureManager.java`, `SuddenDeath.java` |
| 11 | All custom mobs of the same type shared the same `ItemStack` instances for equipment (deserialized once and handed to every entity). | Equipment is cloned per spawn. | `Features/CustomMobs.java` |
| 12 | `ItemUtils` logging threw `NullPointerException` when the plugin instance was unavailable (unit tests, early failure paths). | Null-safe logging helpers. | `Utils/ItemUtils.java` |
| 13 | `ClaimManager` performed `Class.forName` / `getMethod` reflection for SuperiorSkyblock2 and GriefPrevention on every block check (craters = thousands of calls). | All reflection resolved once at startup; results cached per chunk. | `Managers/ClaimManager.java` |
| 14 | `EventManager` kept its world status map in a static field, so a plugin reload could observe stale events. | Map is now per-instance. | `Managers/EventManager.java` |
| 15 | Thunderstorm used `getHighestBlockAt` for a strike offset up to 5 blocks away, which can synchronously load a neighbouring chunk. | Skip strikes whose target chunk is not loaded. | `Features/world/Thunderstorm.java` |
| 16 | MeteorRain called `getHighestBlockYAt` for meteor targets and every crater scorch/fire block, synchronously loading chunks during impacts. | Skip targets and crater voxels in unloaded chunks. | `Features/world/MeteorRain.java` |
| 17 | Whispers of the Desert picked spawn positions up to 10 blocks away and could sync-load a chunk at the border. | Return null when the spawn chunk is not loaded. | `Features/world/WhispersOfTheDesertFeature.java` |
| 18 | Blood Moon monsters received Speed/Strength/Resistance with `Integer.MAX_VALUE` duration, so buffs persisted after the event ended (`close()` only cleared player Nausea). | Buffs last 200 ticks and are refreshed on the 180-tick event cycle; `close()` removes them from tracked monsters and clears the set. | `Features/world/BloodMoon.java` |
| 19 | `NoInteractItemEntity` registered one `InventoryPickupItemEvent` listener per dropped item, inflating the handler list during world events. | One shared `Guard` listener tracks guarded item UUIDs and unregisters when the set empties. | `Utils/NoInteractItemEntity.java` |
| 20 | `/sds reload` at night could immediately roll a brand-new world event and overwrite the current world status. | `EventManager.refresh()` now only closes events whose feature was disabled and resets daytime worlds; the regular 80-tick loop still rolls events. | `Managers/EventManager.java` |
| 21 | `ZombieBreakBlockFeature` scheduled `processZombieBreakBlock` with `runTaskLaterAsynchronously`, reading entity state and querying WorldGuard off the main thread. | Scheduling now uses `runTaskLater` (main thread) and iterates the shared `EntityRegistry` with per-type buckets. | `Features/mob/hostile/ZombieBreakBlockFeature.java` |
| 22 | `StatEditor` handled chat input on the async chat thread: it wrote and saved config files and opened inventories from a non-main thread. | The chat event only cancels and captures the message; parsing and applying run in a main-thread task. | `GUI/StatEditor.java` |
| 23 | `SpigotPlugin.checkForUpdate` read `plugin.getConfig()` inside the async update task. | `update-notify` is read on the main thread before the async task starts. | `Utils/SpigotPlugin.java` |
| 24 | `WorldEventHandler` instances kept their `runTaskTimer` alive and never unregistered listeners on plugin disable (ghost handlers after a reload). | Event handlers register on `TickDirector` with an unregister handle; `EventManager.shutdown()` closes every active handler on disable. | `Features/world/WorldEventHandler.java`, `Managers/EventManager.java` |
| 25 | Bleeding auto-stop was a `BukkitRunnable` stored on `PlayerData`; the task object outlived the state flag and had to be cancelled on quit. | Bleeding carries a `bleedingExpiresAt` timestamp (ms); the 60-tick loop clears the flag and notifies the player when it passes. No timer objects remain. | `Player/PlayerData.java`, `Features/player/BleedingFeature.java` |
| 26 | An `EffectQueue` effect that scheduled another effect (Wither MachineGun volley -> projectile) mutated the task list during iteration, risking `ConcurrentModificationException` inside the heartbeat. | `schedule()` appends to a pending list while the queue is ticking; pending tasks are merged after iteration (next tick), with a regression test. | `core/schedule/EffectQueue.java` |
| 27 | Meteor flight sent one `BLOCK_CHANGE` packet per fake voxel per player every 2 ticks and re-sent the full voxel set each render (size-10 meteors: ~1,000 packets/player/s), rebuilding a `Location` + `HashMap` per voxel. | Positions are packed into longs; each render sends only the delta (new positions + stale clears) batched as `MULTI_BLOCK_CHANGE` per chunk section; if the batch fails once, the renderer permanently falls back to reused per-block packets. | `Features/world/MeteorRain.java` |
| 28 | Meteor impact did a full synchronous `preScanCraterVolume` pass (~500k block reads) inside the impact tick, then excavated 3 spheres/tick synchronously, and the post-crater clear/scorch/floating sweeps (~300k reads) ran in a single delayed tick - the exact ticks the plan budgets at 0 > 100 ms. | The pre-scan ring recording is folded into the per-sphere scan (records the radius..radius+1.5 shell while excavating); excavation and the three post sweeps are resumable state machines on `EffectQueue` with per-tick budgets (2,048 excavation ops; 64/128/32 columns per phase) and cached `isChunkLoaded` guards. | `Features/world/MeteorRain.java` |
| 29 | Path destruction allocated a `Location` per voxel (~343/tick) and ran the claim/WorldGuard query before even reading the block type. | Squared-distance integer loops, packed-long keys for `destroyedBlocksInFlight`, blocks and protection only evaluated for in-radius candidates. | `Features/world/MeteorRain.java` |
| 30 | `recoveryBlockCount` was never decremented after a crater finished restoring, so once 65,536 blocks had ever been recorded, crater recovery was permanently disabled; `CraterData` keyed blocks by `Location` (~100+ bytes each) and recovery ran on a private `runTaskTimer` that survived world unloads. | Packed-long keys, counter released on recovery completion and world unload, recovery batches run on `TickDirector` (20 t, <=32 blocks/run sized to finish in ~10 min, chunk guards) and unregister on world unload or completion. | `Features/world/MeteorRain.java` |
| 31 | `CrafterInventory` registered its own listener every time the recipe GUI opened (HIGHEST click, drag, move, close and drop handlers), so handler count grew with GUI sessions and cleanup depended on a delayed `HandlerList.unregisterAll` task. | GUI inventories are created with a `CrafterInventory.CrafterHolder`; the single `GuiListener` router dispatches click/drag/move/close events by holder and drop events through an active-session UUID map. The per-instance registration is gone. | `GUI/CrafterInventory.java`, `GUI/listener/GuiListener.java` |
| 32 | Every open feature view started its own 15-tick `runTaskTimer` for the visual-mode material animation; N open GUIs meant N independent timer tasks that only stopped when the tick noticed the GUI had closed. | The animation registers on the shared `TickDirector` 15-tick bucket and unregisters itself when the player leaves the GUI or visual mode is turned off. | `GUI/BaseFeatureView.java` |
| 33 | With WorldGuard absent the plugin crashed in `onLoad` (`NoClassDefFoundError: ...FlagConflictException`) even though `registerFlags()` checked `getPlugin("WorldGuard")` first: the verifier resolves catch-clause classes when `WorldGuardManager` is loaded. | WorldGuard-typed bytecode moved to `Hook/WorldGuardFlags`, loaded only after the plugin-presence check; `WorldGuardManager` no longer references WorldGuard classes in verified code. | `Managers/WorldGuardManager.java`, `Hook/WorldGuardFlags.java` |
| 34 | Zombies broke blocks inside a WorldGuard region with `sds-break: deny`: the empty-region-set cache was keyed per chunk, so an empty answer for one point (e.g., a zombie standing below the region's Y range) was served to every other point in that chunk for 2 s, including points inside the region. Reproduced live: same location returned `size=0 ALLOW` and `size=1 DENY` within one second depending on cache state. | Removed the per-chunk empty-set cache from `WorldGuardOn`; each `sds-*` check queries WorldGuard directly (a flat region index lookup, negligible cost). | `Hook/WorldGuardOn.java` |
| 35 | `ZombieBreakBlockFeature` checked claims/flags once when a break started; edits to the claim/region while the 5+ tick animation ran (or the post-break continuation chain) could still destroy the block. | The candidate block's own location is checked (not just the zombie's), and the claim + `sds-break` flag are re-checked at the block location immediately before the destroy, aborting and restoring the target otherwise. | `Features/mob/hostile/ZombieBreakBlockFeature.java` |

## Performance fixes (not bug fixes, listed for traceability)

- GUI clicks, drags, closes and secure-item drops are handled by one
  `GuiListener` router instead of per-instance HIGHEST listeners
  (`CrafterInventory`), and the visual-mode animation runs on `TickDirector`
  instead of one Bukkit task per open GUI.
- `/sds debug timings|hooks|counts` exposes TickDirector bucket counts, active
  claim hooks, tracked entities, queued effects and crafter sessions.

- `Feature.isEnabled/getDouble/getString/getBoolean` read the `SettingsService`
  snapshot instead of traversing YAML (76 + 211 call sites).
- `Utils.color` delegates to `TextService` with a bounded component cache;
  `Utils.msg` caches raw message strings until reload.
- Blood screen renders every 4 ticks, reuses one `WorldBorder` per player, and
  keys targets by UUID; decay over 4 ticks uses `coefficient^4` to preserve the
  old fade rate.
- `CustomMobs` spawns never read YAML; weighted tables are rebuilt only on
  enable/reload.
- WorldGuard queries are only cached where caching is sound: claim plugins
  cache per chunk (claims are chunk-aligned), but the WorldGuard empty-set
  per-chunk cache was removed as incorrect (see bug 34) - a direct flat-index
  region lookup is already cheap.
- Every permanent periodic loop now runs on the single `TickDirector`
  heartbeat: player survival loops (60 t), Whispers waves (100 t),
  Zombie Break Block maintenance (10 t), and the world-event roll (80 t);
  `WorldEventHandler` subclasses use the same heartbeat. Only short-lived
  per-action animations create tasks, and those run through `EffectQueue`.
- The admin GUI animation checks feature enablement through the
  `SettingsService` snapshot instead of reading world lists from YAML every
  15 ticks.
- `ArmorPiercingFeature.pendingDeathMessages` is capped at 256 entries.
- `EffectQueue` replaces per-effect `BukkitRunnable` tickers for short-lived
  visuals: bounded at 512 effects, 1.5 ms/tick budget with deferral, TTL
  termination, and deferred scheduling for nested effects. Converted: Breeze
  Dash (shots + wind-charge trail + dash trail), Thunderstorm lightning
  channel, Dangerous Coal fuse, Fall Stun dust ring, Electricity Shock hurt
  ticks, Stray Frost snowflakes, Ender Power dust spiral, Witch Scrolls orbit,
  Abyssal Vortex, Spider webs (projectile + continuous fire), Skeleton features
  (bone grenade, shocking arrows, fireball, frost curse), Wither Rush,
  Trident's Wrath, Undead Gunners rockets, Homing Flame Barrage, Phantom Blade,
  Pillager firework trail, Immortal Evoker (totem particles, fangs, pull),
  Wither MachineGun, Whispers husk rise + ambush pull, and the Zombie Break
  Block animation (handles stored in `activeBreakingTasks`).
- MeteorRain: fake flight voxels are diffed and batched into one
  `MULTI_BLOCK_CHANGE` per chunk section per player (per-block fallback),
  flight/path destruction uses integer loops with packed-long keys, crater
  excavation and post sweeps are budgeted `EffectQueue` effects (2,048 ops /
  64-128 columns per tick), and crater recovery is a `TickDirector` ticker
  keyed by packed longs instead of `Location` objects.
