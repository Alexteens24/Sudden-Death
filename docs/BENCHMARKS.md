# Benchmark protocol and results

Status: **executed 2026-12-02/03** against baseline 2.3.2 and candidate
3.0.0-alpha.4, following the protocol below with the documented deviations.
Raw spark metadata JSON for every run is kept outside the repository in
`sd-bench/results/<label>-<scenario>.json`.

## Environment

- Paper 1.21.11 build 132, Java 25 (OpenJDK 25.0.5.1), `-Xms1G -Xmx2G`.
- One world, offline mode, no other players; ViaVersion/ViaBackwards present
  so mineflayer bots (client 1.21.8) can join.
- ProtocolLib 5.5.0-SNAPSHOT, spark, WorldGuard 7.0.17 (Modrinth), WorldEdit.
- Same server, same JVM flags, same config files and world for both jars.
- Warm-up: 180 s after load setup, then one spark profiler run
  (`/spark profiler start --timeout N`).
- Values below are `metadata.platformStatistics.mspt.last5m` and
  `tps.last5m` from the uploaded profile (`?raw=1` JSON).

## Scenarios

| ID | Scenario | Load | Profile |
|---|---|---|---|
| S1 | Idle | no players | 300 s |
| S2 | Idle + 20 bots | 20 mineflayer bots standing in spawn chunks | 300 s |
| S3 | Combat | 20 bots attacking + 200 zombies summoned | 300 s |
| S4 | Meteor rain | `/sds start meteor-rain` via bot, 5 impacts | 180 s |
| S5 | Blood moon | `/sds start blood-moon` via bot | 180 s |
| S6 | Tooled zombies | 100 zombies summoned (zombie-tools chance 89%) | 300 s |

## Results (MSPT ms, mean / p95 / max; TPS last5m)

| Scenario | Baseline 2.3.2 | Candidate 3.0.0-alpha.4 | Delta p95 | TPS base / cand |
|---|---|---|---|---|
| S1 | 0.11 / 0.20 / 26.1 | 0.10 / 0.15 / 25.7 | −24.7% | 20.00 / 20.00 |
| S2 | 6.59 / 16.75 / 100.2 | 3.50 / 6.29 / 142.9 | **−62.4%** | 20.00 / 20.00 |
| S3 | 6.04 / 11.86 / 89.4 | 2.86 / 4.91 / 46.7 | **−58.6%** | 20.00 / 20.00 |
| S4 | 12.63 / 33.47 / 736.2 | 3.76 / 5.62 / 266.2 | **−83.2%** | 19.57 / 20.00 |
| S5 | 3.73 / 7.55 / 76.4 | 2.76 / 4.50 / 24.0 | **−40.3%** | 20.00 / 20.00 |
| S6 | 0.11 / 0.18 / 47.1 | 0.07 / 0.10 / 18.9 | **−41.7%** | 20.00 / 20.00 |

Steady-state check (max MSPT in the final minute of each profile, after
transients):

| Scenario | Baseline last1m max | Candidate last1m max |
|---|---|---|
| S2 | 64.0 | 31.9 |
| S3 | 43.1 | 9.5 |
| S4 | 572.1 | **93.9** |
| S5 | 25.0 | 11.5 |
| S6 | 0.3 | 0.2 |

## Acceptance verdicts

| Target | Result | Verdict |
|---|---|---|
| S2: p95 at least 20% better | −62.4% | Pass |
| S3: p95 at least 25% lower | −58.6% | Pass |
| S4: zero ticks > 100 ms per impact | 266 ms tick in the full 5-minute window (early impacts), last-minute max 93.9 ms; baseline 736 ms / 572 ms | **Partial** - massive improvement, strict zero-spike target not met |
| S5: zero ticks > 50 ms | max 24.0 ms | Pass |
| S6: no async Bukkit API calls | `searchForNearbyPlayers` async call removed (code review, `ZombieBreakBlockFeature`); no async API paths added | Pass |
| Plugin-attributed CPU −40% in S3 profile | not extractable: the `?raw=1` metadata JSON contains no sampled call tree (`metrics: null`) | Not measured - deviation |

The S4 residual spike (266 ms, down from 736 ms) happens during the initial
impact burst; by the final minute the candidate holds max 93.9 ms while the
baseline stays at 572 ms. It is consistent with first-impact chunk work
(mesas/vegetation scans warm-up) rather than per-tick craters, but this was
not decomposed further - the spark call tree is inside the binary
`.sparkprofile`, which uses spark's internal compression and could not be
parsed off-server.

## Live verification (claim deny/control retest)

24 zombies summoned inside a WorldGuard region (`sds-break`, `sds-event`,
`sds-effect` = DENY) around a sealed 3x5x3 stone cube:

- Deny phase (120 s): all 6 monitored wall blocks INTACT - no break got past
  the region flags.
- Control phase, same zombies, region removed (`/rg remove sdsclaim`, 150 s):
  the two low-wall blocks the eye-level ray targets were broken; mid, roof
  and north blocks stayed intact - the feature still breaks when unprotected.
- 0 SEVERE/exception lines in the server log for the whole run.

This retest is what exposed bug 34 (per-chunk empty-region cache) in
`docs/BUGFIXES.md`; the results above are from the post-fix jar.

## Protocol deviations

- Metric source: spark uploaded profile via `?raw=1` JSON instead of
  `/spark heapsum` and 300 s-only profiler runs.
- Warm-up 180 s instead of 5 minutes; single run per scenario instead of
  median-of-two (time budget; per-scenario variance was small on identical
  idle loads).
- S4/S5 profiles run 180 s (events finish quickly); others 300 s.
- Baseline jar is the HEAD (2.3.2) build compiled against Paper 1.21.11 with
  three minimal fixes (attribute constant renames, `paper-api` bump, single
  `catch (Throwable)` around WorldGuard flag registration). No behavioral
  changes.
- Candidate s5/s6 were measured in a separate re-run the next morning (same
  jar, protocol and world) after the overnight session ended before the last
  two profiles completed.
- Server memory/CPU shared with the bot processes on the same machine; TPS
  and MSPT stayed at 20.00 in every candidate run, so the box was not
  saturated.
- Bots connect through ViaVersion/ViaBackwards at client 1.21.8 (mineflayer
  protocol support ceiling); server-side load is unchanged by that.

## How to run

```bash
# build the jar
bash gradlew build
cp build/libs/SuddenDeath-3.0.0-alpha.4.jar <server>/plugins/

# full matrix (baseline vs candidate, restarts server per scenario)
bash <bench-dir>/run-all.sh > matrix.log 2>&1

# single scenario on a running server
WARMUP_SECONDS=180 bash <bench-dir>/bench.sh <label> s3 300

# live in-game checks (/sdmob CRUD, reload, claim deny) + 30 min soak
bash <bench-dir>/live-test.sh && bash <bench-dir>/soak.sh 30
```

The harness lives outside this repository (`sd-bench/` with `bench.sh`,
`run-all.sh`, `rerun-tail.sh`, `live-test.sh`, `soak.sh`, `live-test.js` and
the mineflayer bot driver `sd-bots/bots.js`).
