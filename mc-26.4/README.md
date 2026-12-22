# Isekai API

> Build any world from datapack — a toolbox of neutral worldgen primitives for shape, biomes, dimensions, and re-placing existing content. Minecraft 26.4.
> **Unrelated to the *Isekai Adventure* modpack.**

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![NeoForge 26.4](https://img.shields.io/badge/NeoForge-26.4-orange.svg)](https://neoforged.net)
[![Fabric 26.4](https://img.shields.io/badge/Fabric-26.4-blue.svg)](https://fabricmc.net)

**This cell targets Minecraft 26.4** (NeoForge 26.4.0.21-beta and Fabric Loader 0.20.1+ /
Fabric API 0.169.3+26.4). It is not compatible with 1.21.1 or 26.3 worlds beyond what a
datapack port gives you — the JSON shapes below are the 26.4 ones.

**Not included in 26.4:** the WoodSet API and the GameTest suites. Their sources stay in
the tree for reference but are excluded from the build (WoodSet's data generation needs
the NeoForge model datagen that 26.x removed; on 26.4 NeoForge the wood audit degrades
to a skip, as on Fabric). [`examples/4_wood/`](examples/4_wood/) is therefore 1.21.1-cell
content and is not compiled or verified in this cell. Everything else — worldshapes,
injections, templates and the other examples — is built and tested here.

---

## What is Isekai API?

Isekai API is a toolbox for the *shape and rules* of a Minecraft world — not a world, but the machine that makes worlds.

Think of it the way HTML's `div`/`span` are primitives for any web page, not a tool for one specific site. Isekai gives you a small set of neutral, composable primitives — terrain shape, biome placement, surface blocks, new dimensions, atmosphere, placement control, and re-placement of existing content — and you combine them to express *any* worldshape you can imagine: floating islands, submerged worlds, hollow earths, archipelagos, mesa canyons, fully inverted Y axes, anything.

A worldshape describes **one dimension**. Feature removal and addition, structure exclusion, mob spawn changes and (on noise-based generators) carver changes apply only in the dimension the descriptor names, so the same biome can behave differently in two dimensions. Biome attributes — climate and visual/sound effects — are still written to the shared biome and cannot differ by dimension; use `applies_to` to bound which biomes a descriptor edits.

It ships no biomes, structures, or themes of its own. **Built to be built on — however you want to use it, you're welcome:** datapack worldshapes, full Java mods, modpack glue, quick experiments, total conversions. The same primitives power everything; there's no privileged "first-party" path.

## Quick start — a floating-island world in 2 files

No Java, no `noise_settings` copy. Reference the shipped `isekai_api:hooked_overworld` preset for a
new dimension, then override just its terrain-shape hook:

```jsonc
// data/<modid>/dimension/skyland.json  — the dimension
{
  "type": "minecraft:overworld",
  "generator": {
    "type": "minecraft:noise",
    "settings": "isekai_api:hooked_overworld",
    "biome_source": { "type": "minecraft:fixed", "biome": "minecraft:plains" }
  }
}
```
```jsonc
// data/isekai_api/worldgen/density_function/hook/final_density.json  — the shape (overrides the preset default)
{
  "type": "isekai_api:squeeze",
  "argument": { "type": "minecraft:upscale", "x": { "mode": "interpolate_linear", "cell_size": 16 }, "y": { "mode": "interpolate_linear", "cell_size": 16 }, "z": { "mode": "interpolate_linear", "cell_size": 16 }, "input": {
    "type": "minecraft:blend_density", "input": {
      "type": "isekai_api:band_density",
      "active_min_y": 50, "active_max_y": 200, "gradient_width": 30,
      "noise": { "type": "isekai_api:blended_noise", "size_xz": 320, "size_y": 240 }
    }}}
}
```

Add `isekai_api` to your loader metadata deps (`neoforge.mods.toml` on NeoForge,
`fabric.mod.json` depends on Fabric), launch, create a world, and travel to the
`skyland` dimension. Change only the hook to change the world — `band_density.invert: true` hangs
the terrain from the top; `solidity_bias` shifts islands ↔ continents. The full example (with a
README) is [`examples/1_shape/floating_island/`](examples/1_shape/floating_island/).

> The hook override sits in the `isekai_api` namespace because that is how a **datapack** replaces
> the mod's default hook (datapack resources load above mod-jar resources — deterministic). Ship
> shape overrides as a datapack, not a second mod jar, and treat a preset as single-owner per world.

**Nether-shaped worlds.** `isekai_api:hooked_nether` is the nether twin: `min_y 0`/`height 128`,
sea level 32, netherrack/lava defaults, vanilla nether terrain via `hook/final_density_nether`,
and the `vanilla_nether_surface` delegate (bedrock roof included). It keeps vanilla's
`temperature`/`vegetation` axes, so existing nether biome layouts still work; override
`data/isekai_api/worldgen/density_function/hook/final_density_nether.json` to reshape it. The
separate hook id means overworld and nether overrides never collide. Its two worldshape surface
hooks name `minecraft:the_nether`; retarget them if you use the preset for a *new* dimension.

**Other entry points.** Three steps, mapped to examples: **shape** → [`1_shape/`](examples/1_shape/)
· **biome/block placement** → [`2_placement/`](examples/2_placement/) · **adaptation** (ore Y-remap,
structure gating, atmosphere) → [`3_adaptation/`](examples/3_adaptation/). Replacing the overworld
itself (not adding a dimension)? [`templates/minimal_overworld.json`](examples/templates/minimal_overworld.json)
is the whole `minecraft:overworld` noise_settings in ~30 lines. Every datapack key is in
**[docs/DATAPACK_REFERENCE.md](docs/DATAPACK_REFERENCE.md)**.

**Java modder.** Add `isekai_api` as a `compileOnly` dependency, then use the facade — `Isekai.query()` to read vanilla worldgen rules and `Isekai.remap()` to declare a worldshape (see [Java facade](#java-facade)). Everything outside the `com.kuronami.isekaiapi.api` package is marked `@ApiStatus.Internal`; you only ever touch the `api` package.

## What it gives you

### 17 neutral density function primitives + 5 worldshape composers

Registered under the `isekai_api:` namespace (mod id), usable from `noise_settings` JSON or Java:

| Category | Primitives |
|---|---|
| Value sources | `constant`, `coordinate` (axis x/y/z) |
| Arithmetic | `add`, `multiply`, `negate`, `abs` |
| Mapping | `quarter_negative` (vanilla `quarter_negative` re-exposed — `Mapped.Type` is package-private) |
| Range | `clamp` |
| Combinators | `min`, `max`, `lerp`, `step` |
| Spatial reference | `distance` (mode xz / xyz) |
| Coordinate transforms | `translate`, `scale_coord` (negative factors mirror the axis), `repeat` (XZ-plane tiling) |
| Masks | `mask_y_range` |
| **Worldshape composers** | `squeeze`, `y_envelope`, `blended_noise`, `band_density`, `sloped_density` |

The five worldshape composers build common terrain patterns without leaking consumer-theme names into the API:

- **`squeeze`** — vanilla tone-mapping (`x/2 - x^3/24` clamped to [-1, 1]). Re-implementation because `DensityFunctions.Mapped.Type` is package-private and unreachable from outside.
- **`y_envelope(active_min_y, active_max_y, gradient_width, invert)`** — pure Y-axis mask. Returns 1 inside the active band, 0 outside, linear ramp through `gradient_width`. `invert: true` flips polarity (1 outside, 0 inside) — foundation for hollow-shell / inverted worlds.
- **`blended_noise(size_xz, size_y, smear_multiplier)`** — `old_blended_noise` wrapper with `xz_scale`/`y_scale` fixed at 0.25. Bigger `size_xz` = chunkier terrain blobs; bigger `size_y` = taller ones.
- **`band_density(active_min_y, active_max_y, gradient_width, invert, noise)`** — composer that takes any noise source and an active Y-band, wraps it in the standard `(-0.05 + -0.1 + mul(y_envelope, ...) + ...)` tree, then `blend_density` + `upscale`. Drop in your noise via the `noise` field; wrap the result in `minecraft:squeeze` for the final tone.
- **`sloped_density(depth_field, factor, base_noise)`** — emits the vanilla `sloped_cheese` shape `add(mul(4, quarter_negative(mul(depth_field, factor))), base_noise)` from neutral inputs, encapsulating the anti-terracing knowledge (full-weight 3D base noise) without theme vocabulary.

Vanilla density functions stay accessible via standard `minecraft:` keys — Isekai does not re-export them. Compose Isekai primitives with vanilla density via standard density function references.

### Biome sources

Density functions decide the *shape* of terrain; the biome source decides *which biome goes where*. Isekai offers three — all go in a dimension's `biome_source` field, pick whichever fits. Besides `rule` and `climate_zones` below, **`isekai_api:override`** wraps any biome source (vanilla `multi_noise` included) and replaces the biome inside zone footprints, leaving every other position to the base; see [DATAPACK_REFERENCE.md](docs/DATAPACK_REFERENCE.md).

**`isekai_api:rule`** — places biomes by spatial `BiomeZone` rules (Y bands, radial distance, noise threshold, edge jitter, combinators), evaluated in declaration order; first match wins. Suited to layered / radial / explicitly-shaped worlds. Reference it from a dimension's `biome_source` field:

```jsonc
// data/<ns>/dimension/<name>.json → generator.biome_source
{
  "type": "isekai_api:rule",
  "rules": [
    { "biome": "minecraft:plains",     "zone": { "type": "isekai_api:y_above", "y": 100 } },
    { "biome": "minecraft:deep_dark",  "zone": { "type": "isekai_api:y_below", "y": 0 } },
    { "biome": "minecraft:basalt_deltas", "zone": { "type": "isekai_api:always" } }   // catch-all last
  ]
}
```

`BiomeZone` is a neutral spatial condition evaluated at biome-grid resolution (one sample per 4 blocks, before terrain exists). It dispatches on `"type"` with 15 variants:

| Variant | Payload | Matches |
|---|---|---|
| `isekai_api:always` | — | everywhere (use as the catch-all last entry) |
| `isekai_api:y_above` | `{ y }` | block Y ≥ y |
| `isekai_api:y_below` | `{ y }` | block Y < y |
| `isekai_api:y_between` | `{ min, max }` | min ≤ block Y < max |
| `isekai_api:within_distance` | `{ radius, [center_x], [center_z] }` | XZ distance from center ≤ radius |
| `isekai_api:beyond_distance` | `{ radius, [center_x], [center_z] }` | XZ distance > radius |
| `isekai_api:box` | `{ min_x, max_x, min_z, max_z, min_y?, max_y? }` | inside an inclusive block-space box |
| `isekai_api:chunk_box` | `{ min_chunk_x, max_chunk_x, min_chunk_z, max_chunk_z }` | inside an inclusive chunk-aligned box, full height |
| `isekai_api:and` | `{ all: [...] }` | all inner zones match |
| `isekai_api:or` | `{ any: [...] }` | any inner zone matches |
| `isekai_api:not` | `{ inner }` | inner zone does not match |
| `isekai_api:base_biome` | `{ biome }` (id, list, or `#tag`) | the wrapped source's own answer is one of `biome` — inside `override` only |
| `isekai_api:climate` | `{ temperature?, humidity?, continentalness?, erosion?, weirdness?, depth? }` | the vanilla climate sample falls inside every axis given |

This makes arbitrary biome distributions expressible from datapack: vertical layers, concentric rings, half-and-half regions, etc.

Two more variants, `isekai_api:noise_threshold` and `isekai_api:edge_jitter`, break those shapes up with noise. Their `seed` field is folded together with the **world seed**, so one pack draws a different pattern in every world and the same pattern for the same world seed — see [DATAPACK_REFERENCE.md](docs/DATAPACK_REFERENCE.md). Every other variant above is fixed geometry, unaffected by the seed.

`base_biome` and `climate` read world state instead of the coordinate: the wrapped source's own answer (so an `override` patch follows the base's borders) and the vanilla climate sample (so a `climate_zones` rule can be used anywhere a zone goes). Only a biome source can supply that state, so `base_biome` answers false under `rule`.

**`isekai_api:climate_zones`** — places biomes by matching the vanilla climate axes (temperature / humidity / continentalness / erosion / weirdness / depth) against per-rule range constraints. Same purpose as vanilla `minecraft:multi_noise` but each rule lists only the axes it cares about (others default to no constraint), and order is explicit (first match wins) instead of vanilla's nearest-point matching. Suited to Overworld-style multi-biome worlds where biome choice is climate-driven rather than position-driven.

### New dimensions

A new dimension is pure datapack — no Java. Combine `dimension/` + `dimension_type/` + `worldgen/noise_settings/` with the `isekai_api:rule` biome source (which biomes) and `isekai_api:band_density` (terrain shape). New biomes are likewise plain `worldgen/biome/` JSON, placed by the rule biome source.

If you're **overriding** vanilla's `minecraft:normal` world_preset to customise the overworld instead of adding a new dimension, you must re-declare the Nether and End stanzas verbatim — leaving them out silently breaks those dimensions. The Isekai validator warns on server start when this trap fires; see [`examples/templates/world_preset_normal_override.json`](examples/templates/world_preset_normal_override.json) for an annotated copy-paste starting point.

### Per-biome surface block overrides

Two `MaterialRule` types let you re-skin per-biome blocks without writing surface rule trees by hand:

- **`isekai_api:worldshape_surface_top`** — overrides the top block of matched biomes (e.g. "in moon biomes, top with moon_regolith instead of grass") from the worldshape's `block_overrides.surface_top` map.
- **`isekai_api:worldshape_default_block`** — overrides the default block (the stone-equivalent bulk fill) from `block_overrides.default_block`.

Wire either rule into your dimension's `material_rule` sequence (named `surface_rule` before 26.4) — prepend `worldshape_surface_top` **bare and first** (it self-gates to the topmost surface block, so no `stone_depth` wrapper is needed). On 26.4 the vanilla rule ends with an unconditional stone fill, so `worldshape_default_block` cannot simply go last: place it **before** that fill so the surface band stays intact and only sub-surface stone gets remapped. When the base is `isekai_api:vanilla_overworld_surface`, write `{ "type": "isekai_api:vanilla_overworld_surface", "include_default_stone": false }`, then `worldshape_default_block`, then a final `{ "type": "minecraft:block", "result_state": "minecraft:stone" }`. An `isekai_api:add_surface_rule` with `placement: append` performs that insertion itself when the base rule ends in a plain block rule.

A third rule, **`isekai_api:strata`**, takes an ordered list of `{block, thickness}` bands measured downward from the floor surface — collapses an N-layer nested `stone_depth` sequence (e.g. sand → sandstone → stone) into one flat list.

### Tree placers — neutral geometry

Used as the `trunk_placer` / `foliage_placer` of a vanilla `minecraft:tree` configured feature. The wood/leaf blocks come from the feature's own `trunk_provider` / `foliage_provider` slots — the placer only decides geometry. Compose any trunk with any foliage. Spread leaves are placed with their `LeavesBlock.DISTANCE` pinned, so they survive worldgen; on the first tick the game recomputes the real distance from the trunk, and a leaf more than six steps from a log decays as a vanilla leaf does.

| | Placers |
|---|---|
| Trunks | `leaning` (palm/wind-bent, optional sandy beach mode, optional single-tip crown), `curved` (bends while it climbs, axis follows the bend, one crown at the tip), `branching` (vertical + N upward branches, one crown per branch tip) |
| Foliage | `sphere` (ellipsoid), `fan` (palm head), `frond` (eight arched, drooping fronds), `cone` (linear or concave taper — conifer), `disc` (flat umbrella), `weeping` (stacked discs + hanging strands — willow) |

See [docs/DATAPACK_REFERENCE.md](docs/DATAPACK_REFERENCE.md#tree-placers-isekai_api) for the full field list and a minimal palm example.

### Placement modifiers

Beyond vanilla `count`/`in_square`/`rarity_filter`/etc.:

- **`isekai_api:surface_relative`** / **`fluid_relative`** — anchor to the world surface or the water column top/bottom + offset.
- **`isekai_api:in_block_context`** — gate placement on the surrounding block context (match a block/tag, optionally require air above, optionally exclude in fluid).
- **`isekai_api:spatial_predicate`** — gate placement on any `SpatialPredicate` (Y range, slope, near block, near biome…).
- **`isekai_api:scatter`** — jitter the input into N samples within a radius, optionally rejecting any sample within `min_spacing` blocks of an already-accepted one. Replaces `count + in_square` whenever you want clustered features that don't stack on each other. 26.4 validates a biome's placement range against `[-16, 31]` blocks (`Biome.java`), so a radius of 17 or more can fail biome loading when the feature is placed from biome JSON; the codec itself allows 1–32.
- **`isekai_api:fluid_edge`** — accept positions within (or beyond) `max_distance` blocks of a fluid. Pure distance filter — use for placements that need a water-adjacent context without baking "shoreline" into the API. The optional `vertical_range` (`{"below": n, "above": n}`, default both 0) searches a band of heights instead of one level, so a tree anchored at sea level sees a pool surface several blocks higher.
- **`isekai_api:slope_filter`** — accept positions whose local heightmap slope falls in `[min, max]`. 0 = flat, 1 ≈ 45°+ cliff.

### Features — neutral geometric primitives

Two `Feature<?>` types for the patterns consumers hit constantly:

- **`isekai_api:cluster`** — random-walk BFS blob of N connected blocks. Use for moss patches, dirt veins, fungus spreads, ore clusters.
- **`isekai_api:pool`** — a bounded body of fluid dug into the terrain, using vanilla `LakeFeature`'s algorithm: an outline built from 4–7 random ellipsoids (never a circle), a shell lined with `rim_block`, and a containment test that refuses to place at all unless the surrounding terrain can hold the fluid. Dodges the `waterlogged_vegetation_patch` grass→dirt drowning trap.

### Structures — set-pieces

Two Structure types, both datapack-only (zero Java), both getting `/locate`, biome filtering, generation-step ordering, and `structure_set` spacing for free:

- **`isekai_api:grounded_template`** — places a hand-authored NBT template on flat, dry ground. Vanilla `minecraft:jigsaw` gates placement on biome alone, so a biome assigned by climate doesn't track the waterline or terrain steepness and an NBT set-piece spawns half-submerged in shallow sea or tilted across a cliff. This adds the two gates vanilla can't express in a datapack — `clearance_above_fluid` (every footprint column must clear sea level) and `max_slope` (the footprint must be level enough) — while reusing vanilla template machinery (correct per-chunk placement) and honouring `terrain_adaptation: beard_thin`. The right tool for a coordinated landmark whose blocks must line up — an oasis (pool + beach + clustered trees), a ruin, a well.
- **`isekai_api:assembled`** — places a list of `PlacedFeature`s at one origin (Y snapped to the live surface). For a *loose scatter* of independent features near a point (a few boulders and bushes) — **not** coordinated set-pieces, since each feature re-decides its own placement. Reach for `grounded_template` (above) or vanilla `minecraft:jigsaw` for those.

For the canonical coordinated-set-piece workflow (hand-authored NBT + `minecraft:jigsaw` with `beard_thin`), see [docs/DATAPACK_REFERENCE.md](docs/DATAPACK_REFERENCE.md) → "set-pieces".

### Per-biome atmosphere overrides

The worldshape descriptor's `atmosphere` field overrides every per-biome `BiomeSpecialEffects` value plus climate axes — colours (sky / fog / water / water_fog / foliage / grass), precipitation / temperature / downfall, and (under `effects_extras`) grass-colour algorithm, ambient particles, ambient loop / mood / additions sound, and background music. Plus spawning tunables (creature generation probability, per-entity mob spawn cost). Each field is independently optional — only set what you want to change.

This covers the whole server-side atmosphere surface.

### Client-side rendering — fog and sky overrides

In addition to the per-biome `atmosphere` field, the worldshape descriptor has a `client_atmosphere` field for **dimension-wide rendering overrides** that apply at the camera's current position. Currently exposes:

- `sky_color` — replaces the biome sky colour (day/night, rain/thunder and lightning shading still apply); on dimensions whose `effects` is `minecraft:overworld`
- `fog_color` — overrides the rendered fog colour dimension-wide (or per layer, in a layered worldshape, resolved by camera Y)
- `fog_near_distance` / `fog_far_distance` — fog gradient band, in blocks

Clouds, weather, sun/moon rendering and custom skyboxes remain vanilla; reaching those requires a `DimensionSpecialEffects` subclass + client mixin (not shipped). Use the per-biome `atmosphere.sky_color` instead when the colour has to vary by biome inside one dimension.

### `BiomeSelection` with tag support

`applies_to` accepts either a list of biome keys or an object with both keys and tags:

```jsonc
// list form
"applies_to": ["minecraft:plains", "minecraft:forest", ...]

// tag form — collapse 35 biome entries to one tag
"applies_to": { "tags": ["#minecraft:is_overworld"] }
```

### Rule adaptation layer (registry-backed extension points)

Five composable interfaces let you adapt vanilla / modded rules to your worldshape — no specific worldshape committed to the API surface. Each dispatches on a `"type"` field under the `isekai_api:` namespace, backed by an Isekai custom registry, so a third-party mod can register its own variant from its own mod id (see [Extending the SPI](docs/DATAPACK_REFERENCE.md#extending-the-spi--register-your-own-variant)). The legacy bare `isekai:` prefix is accepted as a deprecated alias.

- **`SpatialPredicate`** (12 built-in records) — `YInRange` / `SolidFloor` / `SolidCeiling` / `TerrainSlope` / `NearBlock` (HolderSet, tag-aware) / `NearBiome` / `InFluid` / `Always` / `Never` plus combinators `And` / `Or` / `Not`. Compose arbitrary structure placement conditions.
- **`RemapStrategy`** (8 built-in variants) — `Identity` / `Linear` / `Inverted` / `FixedRange` / `CountScale` / `BandSplit(List<Band>)` / `ColumnLocal(...)` / `Pipe(List<RemapStrategy>)`. Map vanilla Y bands and feature counts onto your playable range. Every variant is JSON-encodable.
- **`SurfaceAnchor`** (4 built-in variants) — `WorldSurface` / `BelowFluid(fluid)` / `FixedY(y)` / `WorldFloor(start, max_scan)`. Defines what "the surface" means in your worldshape.
- **`TransitionRule`** — `Hard` / `Blend(blend_height)` / `Gap(gap_height)` for the seams between layers of a multi-layer worldshape.
- **`BiomeZone`** (13 built-in variants) — the biome-placement conditions used by the `isekai_api:rule` and `isekai_api:override` biome sources (see above): `always` / `y_above` / `y_below` / `y_between` / `within_distance` / `beyond_distance` / `noise_threshold` (organic noise mask) / `edge_jitter` (perturbs an inner zone's borders with a small noise offset) / `base_biome` (the wrapped source's own answer) / `climate` (the vanilla climate sample) plus combinators `and` / `or` / `not`.

### Biome / Structure modifier integration

Datapack consumers don't need to write any Java. Author the worldshape descriptor as its own
file, then bind it to a dimension with a small biome modifier that references it — it takes
effect at chunk gen:

```jsonc
// data/<ns>/isekai/worldshape/my_world.json — the worldshape descriptor
{
  "dimension": "minecraft:overworld",
  "playable_range": { "min_y": 80, "max_y": 200, "distribution": "uniform" },
  "surface_anchor": { "type": "isekai_api:fixed_y", "y": 150 },
  "ore_strategy": { "type": "isekai_api:linear" },
  "structure_strategy": { "type": "isekai_api:identity" },
  "mob_spawn_strategy": { "type": "isekai_api:identity" },
  "mob_spawn_strategy_by_category": {
    "creature": { "type": "isekai_api:count_scale", "factor": 1.5 },
    "monster":  { "type": "isekai_api:count_scale", "factor": 0.25 }
  },
  "default_structure_predicate": { "type": "isekai_api:y_in_range", "min": 80, "max": 200 },
  "applies_to": ["minecraft:plains"]
}
```
```jsonc
// data/<ns>/neoforge/biome_modifier/my_world.json — bind the descriptor to its dimension
{ "type": "isekai_api:apply_worldshape_ref", "dimension": "minecraft:overworld" }
```
```jsonc
// data/<ns>/neoforge/structure_modifier/my_world.json — the structure side (same pattern)
{ "type": "isekai_api:apply_worldshape_structures_ref", "dimension": "minecraft:overworld" }
```

The biome modifier's three phases then:
- **REMOVE** the descriptor's `exclusions.carvers` and record `exclusions.features` / `exclusions.structures`. Feature removal itself happens at decoration time, and structure removal at generation-point search, so neither needs a shared-biome edit.
- **ADD** the descriptor's `additions`, remap-derived variants of the original placed features (with new Y ranges per `ore_strategy`), and a guarded, predicated copy of every `feature_predicates` entry. Every injected feature carries `isekai_api:dimension_guard`, so it only places in the descriptor's dimension.
- **MODIFY** record the mob spawn rule (`exclusions.mob_spawns` / `additions.mob_spawns` and the optionally per-category strategy) and apply any `atmosphere` overrides (temperature, downfall, colors, etc.). Mob spawn lists are filtered at runtime, not written into the shared biome.

**Features, structures, mob spawns and carvers are scoped per dimension.** The dimension is the id
of the level that is generating the chunk, so this is not nether- or overworld-specific: the end, a
datapack dimension and another mod's dimension behave identically, and two dimensions that share one
`BiomeSource` still get their own scope. `exclusions.features`, the originals taken over by
`ore_strategy`, and the originals replaced by `feature_predicates` are dropped only in the
dimension that declared the worldshape; if a generator bypasses the decoration hook,
`PlacedFeature#placeWithContext` vetoes the same values. `exclusions.structures` vetoes
generation-point search in that dimension; chunk generation resolves the dimension through
`ChunkDimensionIndex`, while `/locate` and `/place` use the level directly. Mob spawn rules are
enforced where the list is read (`NaturalSpawner#mobsAt`, chunk-generation spawn) and, for
exclusions, at `FinalizeSpawnEvent`, which also covers patrols, spawners, spawn eggs and
`/summon`. Carver rules are applied in `NoiseBasedChunkGenerator#applyCarvers`; a dimension with
another generator keeps the old biome-wide behaviour.

A feature another mod adds to a declared biome is moved to a guarded copy for the declaring
dimension, so the other dimension that reuses the biome no longer receives it
(`ForeignFeatureReconciler`). A descriptor no biome modifier references changes nothing.
Because NeoForge runs biome modifiers once at server start and never on `/reload`, adding or
removing a rule needs a restart; the drop and the injected copy are recorded together so a reload
can never make a feature vanish or generate twice.

**Known limits.** Climate and visual/sound effects are biome attributes: they cannot differ by
dimension for a shared biome, and `atmosphere.mob_spawn_costs` /
`creature_generation_probability` are written to the same shared biome. Carver scoping needs a
`NoiseBasedChunkGenerator`; a dimension using another generator, or a subclass that overrides
`applyCarvers` without calling super, keeps the old biome-wide add/remove. A mob that calls
`addFreshEntity` without `finalizeSpawn` bypasses exclusion. `/place structure` skips the
generation-point search, so `exclusions.structures` does not block it. An implementation that
passes only a `LevelHeightAccessor` is not in the chunk index and falls back to `BiomeSource`
matching.

Optional descriptor fields (`exclusions`, `additions`, `atmosphere`, …) default to empty. The
older inline form — `isekai_api:apply_worldshape` with the descriptor embedded in the biome
modifier — still loads but warns; use the `_ref` form above.

See `examples/` for six runnable example datapacks and full JSON schema documentation.

### Java facade

```java
import com.kuronami.isekaiapi.api.Isekai;
import com.kuronami.isekaiapi.api.predicate.SpatialPredicate;
import com.kuronami.isekaiapi.api.query.HeightDistribution;
import com.kuronami.isekaiapi.api.query.VerticalRange;
import com.kuronami.isekaiapi.api.remap.RemapStrategy;
import com.kuronami.isekaiapi.api.remap.SurfaceAnchor;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;

// Read vanilla + modded worldgen rules
Isekai.query().getAllPlacedFeatures();
Isekai.query().getPlacedFeaturesByTag(BiomeTags.IS_OVERWORLD);  // example
Isekai.query().getPlacedFeatureVerticalRangeInDimension(featureKey, Level.NETHER);
Isekai.query().getMobsByCategory(MobCategory.MONSTER);

// Declare a worldshape from Java (alternative to datapack JSON)
Isekai.remap().declareWorldshape(WorldshapeDescriptor.builder()
    .dimension(Level.OVERWORLD)
    .playableRange(new VerticalRange(80, 200, HeightDistribution.UNIFORM))
    .surfaceAnchor(new SurfaceAnchor.FixedY(150))
    .oreStrategy(new RemapStrategy.Linear())
    .structureStrategy(new RemapStrategy.Identity())
    .mobSpawnStrategy(new RemapStrategy.Identity())
    .defaultStructurePredicate(new SpatialPredicate.YInRange(80, 200))
    .priority(110)
    .build());
```

Optional fields (`appliesTo`, `exclusions`, `additions`, `atmosphere`,
`structurePredicates`, `mobSpawnStrategyByCategory`) default to empty / EMPTY when
omitted from the builder chain.

### Commands

| Command | Effect |
|---|---|
| `/isekai version` | Print mod version |
| `/isekai reload` | Trigger `server.reloadResources(...)` |
| `/isekai stats` | Snapshot health check (feature / structure / spawn counts) |
| `/isekai query dimensions` | List dimensions with declared worldshape |
| `/isekai query worldshape <dim>` | Inspect a single dimension's declaration |
| `/isekai query atmosphere <biome>` | Report a biome's resolved sky/fog/water/foliage/grass colors (decimal + hex) |
| `/isekai validate <namespace>` | Validate every `isekai/*.json` under that namespace (on 26.4 the wood-set audit is skipped — WoodSet is not part of this cell) |
| `/isekai validate dimension <dim>` | Runtime diagnosis: LevelStem profile (build height, sea level), `applies_to` that matches no biome, out-of-bounds `playable_range`, features skipped in this dimension |
| `/isekai preview range <id> [dim]` | Show overworld-resolved + per-dim VerticalRange |
| `/isekai preview column <dim> <x> <z>` | Sample the base column at (x, z) and dump the block at each playable-band Y |
| `/isekai dump worldgen` | Write the full snapshot to `<world>/isekai_dump/worldgen.txt` |
| `/isekai dump ore <id>` | Single-feature query |
| `/isekai dump structure <id>` | Single-structure query |
| `/isekai survey <structure> [radius]` | Replay placement over a square of chunks (default radius 64, max 128): candidate chunks, placements, and the gate that rejected the rest. Runs on the server thread inside the command, so the run blocks the tick it started in (radius 128 is 66,049 chunks). Writes `<world>/isekai/survey/<ns>_<path>-r<radius>.json` |
| `/isekai survey blocks <block\|#tag> [radius] [center <x y z>] [biome <biome\|#tag>]` | Generate the square (default radius 8, max 32) and count matching blocks per chunk: tree count, block count, mean/median/min/max, empty share, top-10% concentration and a histogram. One tree = one six-connected group of blocks inside a chunk. One chunk generates per tick and generation is synchronous (tens of ms per fresh chunk), so TPS drops for the length of the run; one run per server at a time. Writes `<world>/isekai/survey/blocks-<target>-r<radius>.json`; generates terrain to disk |
| `/isekai survey biomes <radius> [center <x y z>] [y <y>]` | Sample every 4-block column of a disc through the biome source without generating chunks: biome shares, patch sizes (median, p90) and the six climate axes as percentiles. Writes `<world>/isekai/survey/biomes-<dimension>-r<radius>-<x>_<y>_<z>.json` (radius 16–4096) |
| `/isekai fit <structure> [pos]` | The 3x3 surface grid under one chunk beside the gate limits, the verdict, and each template variant's Y span. Writes `<world>/isekai/fit/<ns>_<path>-<chunkX>_<chunkZ>.json` |

All subcommands require permission level 2 (operators).

## Building from source

```bash
./gradlew build
```

Produces `build/libs/isekai_api-<version>.jar` plus matching `-sources` and `-javadoc` jars.

To depend on Isekai from another mod, add it as a `compileOnly` dependency:

```gradle
repositories { maven { url = "https://raw.githubusercontent.com/KURONAMI333/isekai-api/maven" } }
dependencies { compileOnly "com.kuronami.isekaiapi:isekai_api:3.0.1" }
```

Full coordinates and the compatibility contract are in
[docs/COMPATIBILITY.md](docs/COMPATIBILITY.md#depending-on-isekai-api).

## Examples

`examples/` ships ready-to-copy consumer skeletons plus focused feature demos.

**Headline consumer skeletons** (3-file worldshapes — copy, rename, ship):

| Pack | Demonstrates |
|---|---|
| `sky_archipelago/` | Floating-island overworld via `band_density` + `blended_noise`; `content_overrides.feature_predicates` keeps lakes off cliff edges |
| `flipped/` | Hanging-continent terrain via `band_density` `invert: true` + `solidity_bias` |
| `moon_world/` | Per-biome `block_overrides` (surface + fill) and tag-form `applies_to` (`#minecraft:is_overworld`) |

**Focused feature demos:**

| Pack | Demonstrates |
|---|---|
| `declaration_only/skyland_minimal/` | Smallest valid single-layer descriptor |
| `declaration_only/underground_only/` | `isekai_api:pipe` of `inverted` + `linear`, AND-composed structure predicate |
| `declaration_only/layered_overworld/` | Two-layer stack with `isekai_api:blend` transition |
| `runtime_effects/biome_modifier_demo/` | REMOVE-phase demo (strips lava lakes from desert biomes) |
| `runtime_effects/no_villages/` | Structure modifier disabling all five village variants |
| `runtime_effects/peaceful_plains/` | Per-category mob spawn (creature 1.5×, monster 0.25× in plains) |

See `examples/README.md` for the layout and `docs/DATAPACK_REFERENCE.md` for every key.

## Why neutral primitives, not specialized helpers?

A *universal* worldgen library has to be a small set of primitives you can combine to express *any* worldshape — including ones nobody has thought of yet. Naming primitives after specific use cases (`floating_island`, `tall_mountain`, etc.) freezes the design around those use cases and quietly excludes everything else.

Isekai ships neutral mathematical primitives instead of named helpers. Every consumer — whether a worldshape built by the author or by any third-party modder — expresses its world using only those primitives, with the same expressive power.

## License

[MIT License](LICENSE) — modpack inclusion welcome, no credit required.

## Credits

- Author: KURONAMI

## Downloads and support

Downloads: [CurseForge](https://www.curseforge.com/minecraft/mc-mods/isekai-api) · [GitHub Releases](https://github.com/KURONAMI333/isekai-api/releases/tag/v3.0.0).

For bugs and questions, comment on the [CurseForge page](https://www.curseforge.com/minecraft/mc-mods/isekai-api) or DM [@kuronami333 on X](https://x.com/kuronami333).

[Source](https://github.com/KURONAMI333/isekai-api) · [License](LICENSE)
