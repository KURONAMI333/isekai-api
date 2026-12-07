# Isekai API 3.2.0 — Minecraft 1.20.1 cell

| Item | Value |
|---|---|
| Minecraft | 1.20.1 |
| Loaders | Forge 47.2.30+, Fabric 0.92.1+1.20.1 (Fabric Loader 0.16.9+) |
| Java | 17 (build with JDK 21 via `GW_JDK=21 _tools/gw`; Gradle 8.11) |
| Baseline behaviour | the repo-root 1.21.1 cells (NeoForge / Fabric) |

## Not supported in this cell

- **WoodSet is NeoForge 1.21.1 only.** `api/wood/**`, `impl/wood/**` and
  `client/wood/**` are not ported to 1.20.1 and are absent from these jars.
  Datapack/code using the WoodSet API will not load here.
- **GameTest is not included** in this cell (no `gametest/**` sources, no
  GameTest runs). Coverage comes from the unit tests and the real-server
  verification driver instead.
- `examples/**` is excluded from the jars (same as 1.21.1).

## 1.20.1 format differences (vs the 1.21.1 docs)

The repo-root `README.md`, `docs/DATAPACK_REFERENCE.md` and
`docs/CONSUMER_ROADMAP.md` describe the 1.21.1 (NeoForge) layout. In this
cell:

| Topic | 1.21.1 / NeoForge | 1.20.1 (this cell) |
|---|---|---|
| Biome modifier placement | `data/<ns>/neoforge/biome_modifier/*.json` | `data/<ns>/forge/biome_modifier/*.json` (Forge); Fabric uses its own loader-side handling |
| Structure modifier placement | `data/<ns>/neoforge/structure_modifier/*.json` | `data/<ns>/forge/structure_modifier/*.json` (Forge) |
| `IntProvider` (`minecraft:uniform` etc.) | flat `{"type":…, "min_inclusive":…, "max_inclusive":…}` | wrapped: `{"type":…, "value": {"min_inclusive":…, "max_inclusive":…}}` |
| `BlockState` (`result_state` etc.) | plain string `"minecraft:x"` also accepted | object form only: `{"Name": "minecraft:x"}` |
| Mod-jar datapack visibility (Forge) | n/a | `pack.mcmeta` at the jar root with `pack_format: 15` is required |
| Optional codec fields | lenient `optionalFieldOf` | strict optional handling (`IsekaiCodecs.optionalField`) — unknown/mistyped optional values fail decode instead of falling back silently |

## Changelog note (3.2.0)

- Added: Minecraft 1.20.1 support (Forge + Fabric) for the worldshape,
  biome-source, remap and coexistence-injection (C layer) features.
- Not included in 1.20.1: WoodSet (NeoForge 1.21.1 only), GameTest.
  See "Not supported in this cell" above.
- Fixed in review: Fabric atmosphere sync decoding before buffer release;
  Forge login-time atmosphere sync target; Forge fog-distance override
  cancellation; atmosphere channel direction (S2C only); registered
  codec identity for the coexistence biome source.

The root `CHANGELOG.md` 3.2.0 section should mirror the two bullets above
when the 1.21.1 and 1.20.1 cells are released together.
