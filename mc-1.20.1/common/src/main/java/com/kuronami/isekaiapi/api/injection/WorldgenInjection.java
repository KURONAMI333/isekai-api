package com.kuronami.isekaiapi.api.injection;
import com.kuronami.isekaiapi.registry.IsekaiCodecs;

import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.remap.BiomeSelection;
import com.kuronami.isekaiapi.registry.IsekaiDispatch;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.SurfaceRules;

import java.util.List;
import java.util.Objects;

/**
 * One coexistence-layer declaration: a single, self-contained edit to add to an
 * <em>existing</em> dimension's worldgen without replacing the dimension.
 *
 * <p>Declarations are data. They arrive from datapack JSON under
 * {@code data/<ns>/isekai/injection/*.json} or from Java through
 * {@link IsekaiInjections#register(ResourceLocation, WorldgenInjection)}, and are
 * applied once at server start by the injection applier. Installing Isekai API
 * with no declarations changes nothing: every variant only takes effect where a
 * declaration names it.
 *
 * <p>Every variant carries the same three common fields:
 * <ul>
 *   <li>{@code dimensions} — the dimension keys the declaration applies to.
 *       An empty list applies nowhere (explicit opt-in).</li>
 *   <li>{@code priority} — ordering key, default {@code 0}. Lower runs first;
 *       ties break by declaration id, so application order is deterministic.</li>
 *   <li>{@code predicate} — a {@link LoadPredicate}, default
 *       {@link LoadPredicate.Always}.</li>
 * </ul>
 *
 * <p>Variants, dispatched on {@code "type"}:
 * <ul>
 *   <li>{@code isekai_api:add_surface_rule} — add a surface rule before
 *       ({@code prepend}) or after ({@code append}) the dimension's own rule.</li>
 *   <li>{@code isekai_api:wrap_noise_router} — combine one noise-router field
 *       with a density function ({@code add} / {@code multiply} / {@code min} /
 *       {@code max} / {@code replace}).</li>
 *   <li>{@code isekai_api:force_placement} — inside a zone, the replacement
 *       biome wins outright.</li>
 *   <li>{@code isekai_api:replace_partially} — where the base biome matches a
 *       selection <em>and</em> a zone holds, replace it.</li>
 *   <li>{@code isekai_api:replace_fully} — every occurrence of the selected
 *       biomes becomes the replacement.</li>
 *   <li>{@code isekai_api:add_points} — add climate points to a multi-noise
 *       biome source, growing its climate table.</li>
 * </ul>
 * @since 3.2.0
 */
public sealed interface WorldgenInjection
        permits WorldgenInjection.AddSurfaceRule, WorldgenInjection.WrapNoiseRouter,
        WorldgenInjection.ForceBiomePlacement, WorldgenInjection.ReplaceBiomePartially,
        WorldgenInjection.ReplaceBiomeFully, WorldgenInjection.AddBiomePoints {

    /** Dimension keys this declaration applies to; empty means nowhere. @since 3.2.0 */
    List<ResourceKey<Level>> dimensions();

    /** Ordering key within its application step; lower runs first. @since 3.2.0 */
    int priority();

    /** Load condition gating this declaration. @since 3.2.0 */
    LoadPredicate predicate();

    private static String injectionPath(WorldgenInjection value) {
        if (value instanceof AddSurfaceRule) return "add_surface_rule";
        if (value instanceof WrapNoiseRouter) return "wrap_noise_router";
        if (value instanceof ForceBiomePlacement) return "force_placement";
        if (value instanceof ReplaceBiomePartially) return "replace_partially";
        if (value instanceof ReplaceBiomeFully) return "replace_fully";
        if (value instanceof AddBiomePoints) return "add_points";
        throw new IllegalArgumentException("unknown WorldgenInjection: " + value);
    }

    /** Dispatching codec keyed on the {@code "type"} field. @since 3.2.0 */
    Codec<WorldgenInjection> CODEC = IsekaiDispatch.lazyCodec(
            () -> IsekaiDispatch.TYPE_ID.<WorldgenInjection>dispatch(
                    "type",
                    value -> new ResourceLocation("isekai_api", injectionPath(value)),
                    id -> switch (id.getPath()) {
                        case "add_surface_rule" -> AddSurfaceRule.MAP_CODEC.codec();
                        case "wrap_noise_router" -> WrapNoiseRouter.MAP_CODEC.codec();
                        case "force_placement" -> ForceBiomePlacement.MAP_CODEC.codec();
                        case "replace_partially" -> ReplaceBiomePartially.MAP_CODEC.codec();
                        case "replace_fully" -> ReplaceBiomeFully.MAP_CODEC.codec();
                        case "add_points" -> AddBiomePoints.MAP_CODEC.codec();
                        default -> throw new IllegalArgumentException(
                                "Unknown WorldgenInjection type '" + id + "'. Known types: "
                                        + "[isekai_api:add_surface_rule, isekai_api:wrap_noise_router, "
                                        + "isekai_api:force_placement, isekai_api:replace_partially, "
                                        + "isekai_api:replace_fully, isekai_api:add_points]");
                    }));

    /**
     * Add one surface rule to a dimension, before or after its own rule.
     * Prepended rules are tried first, so a prepended rule wins where it
     * matches; appended rules only fill in where the dimension's own rule (and
     * every earlier append) produced nothing.
     * @since 3.2.0
     */
    record AddSurfaceRule(List<ResourceKey<Level>> dimensions, int priority, LoadPredicate predicate,
                          Placement placement, SurfaceRules.RuleSource rule)
            implements WorldgenInjection {
        public AddSurfaceRule {
            dimensions = List.copyOf(dimensions);
            predicate = predicate == null ? LoadPredicate.ALWAYS : predicate;
            Objects.requireNonNull(placement, "placement");
            Objects.requireNonNull(rule, "rule");
        }

        /** Payload codec (no {@code "type"} field). @since 3.2.0 */
        public static final MapCodec<AddSurfaceRule> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).listOf().fieldOf("dimensions").forGetter(AddSurfaceRule::dimensions),
                IsekaiCodecs.optionalField("priority", Codec.INT, 0).forGetter(AddSurfaceRule::priority),
                IsekaiCodecs.optionalField("predicate", LoadPredicate.CODEC, LoadPredicate.ALWAYS).forGetter(AddSurfaceRule::predicate),
                Placement.CODEC.fieldOf("placement").forGetter(AddSurfaceRule::placement),
                SurfaceRules.RuleSource.CODEC.fieldOf("rule").forGetter(AddSurfaceRule::rule))
                .apply(i, AddSurfaceRule::new));

        /** Where the added rule sits relative to the dimension's own surface rule. @since 3.2.0 */
        public enum Placement implements StringRepresentable {
            /** Before the dimension's own rule. @since 3.2.0 */
            PREPEND("prepend"),
            /** After the dimension's own rule. @since 3.2.0 */
            APPEND("append");

            /** Codec over the serialized names. @since 3.2.0 */
            public static final Codec<Placement> CODEC = StringRepresentable.fromEnum(Placement::values);

            private final String serializedName;

            Placement(String serializedName) {
                this.serializedName = serializedName;
            }

            @Override
            public String getSerializedName() {
                return serializedName;
            }
        }
    }

    /**
     * Combine one field of a dimension's noise router with a density function,
     * leaving the other fourteen fields — and the field's original expression —
     * intact unless the operation is {@code replace}. Surface-rule additions
     * and router wraps for the same dimension are composed into a single
     * rebuilt noise settings, so neither overwrites the other.
     * @since 3.2.0
     */
    record WrapNoiseRouter(List<ResourceKey<Level>> dimensions, int priority, LoadPredicate predicate,
                           RouterField target, Operation operation, DensityFunction function)
            implements WorldgenInjection {
        public WrapNoiseRouter {
            dimensions = List.copyOf(dimensions);
            predicate = predicate == null ? LoadPredicate.ALWAYS : predicate;
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(operation, "operation");
            Objects.requireNonNull(function, "function");
        }

        /** Payload codec (no {@code "type"} field). @since 3.2.0 */
        public static final MapCodec<WrapNoiseRouter> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).listOf().fieldOf("dimensions").forGetter(WrapNoiseRouter::dimensions),
                IsekaiCodecs.optionalField("priority", Codec.INT, 0).forGetter(WrapNoiseRouter::priority),
                IsekaiCodecs.optionalField("predicate", LoadPredicate.CODEC, LoadPredicate.ALWAYS).forGetter(WrapNoiseRouter::predicate),
                RouterField.CODEC.fieldOf("target").forGetter(WrapNoiseRouter::target),
                Operation.CODEC.fieldOf("operation").forGetter(WrapNoiseRouter::operation),
                DensityFunction.HOLDER_HELPER_CODEC.fieldOf("function").forGetter(WrapNoiseRouter::function))
                .apply(i, WrapNoiseRouter::new));

        /** One of the fifteen density-function fields of a noise router. @since 3.2.0 */
        public enum RouterField implements StringRepresentable {
            /** Cave carving / entrances barrier noise. @since 3.2.0 */
            BARRIER("barrier"),
            /** Aquifer floodedness noise. @since 3.2.0 */
            FLUID_LEVEL_FLOODEDNESS("fluid_level_floodedness"),
            /** Aquifer spread noise. @since 3.2.0 */
            FLUID_LEVEL_SPREAD("fluid_level_spread"),
            /** Lava aquifer noise. @since 3.2.0 */
            LAVA("lava"),
            /** Climate temperature noise. @since 3.2.0 */
            TEMPERATURE("temperature"),
            /** Climate vegetation (humidity) noise. @since 3.2.0 */
            VEGETATION("vegetation"),
            /** Continentalness noise. @since 3.2.0 */
            CONTINENTS("continents"),
            /** Erosion noise. @since 3.2.0 */
            EROSION("erosion"),
            /** Depth noise. @since 3.2.0 */
            DEPTH("depth"),
            /** Ridges noise. @since 3.2.0 */
            RIDGES("ridges"),
            /** Density before jaggedness is applied. @since 3.2.0 */
            INITIAL_DENSITY_WITHOUT_JAGGEDNESS("initial_density_without_jaggedness"),
            /** Final terrain density. @since 3.2.0 */
            FINAL_DENSITY("final_density"),
            /** Ore-vein toggle noise. @since 3.2.0 */
            VEIN_TOGGLE("vein_toggle"),
            /** Ore-vein ridged noise. @since 3.2.0 */
            VEIN_RIDGED("vein_ridged"),
            /** Ore-vein gap noise. @since 3.2.0 */
            VEIN_GAP("vein_gap");

            /** Codec over the serialized names. @since 3.2.0 */
            public static final Codec<RouterField> CODEC = StringRepresentable.fromEnum(RouterField::values);

            private final String serializedName;

            RouterField(String serializedName) {
                this.serializedName = serializedName;
            }

            @Override
            public String getSerializedName() {
                return serializedName;
            }
        }

        /** How the wrapping function combines with the field's current value. @since 3.2.0 */
        public enum Operation implements StringRepresentable {
            /** {@code current + function}. @since 3.2.0 */
            ADD("add"),
            /** {@code current * function}. @since 3.2.0 */
            MULTIPLY("multiply"),
            /** {@code min(current, function)}. @since 3.2.0 */
            MIN("min"),
            /** {@code max(current, function)}. @since 3.2.0 */
            MAX("max"),
            /** Discard the current value and use {@code function} alone. @since 3.2.0 */
            REPLACE("replace");

            /** Codec over the serialized names. @since 3.2.0 */
            public static final Codec<Operation> CODEC = StringRepresentable.fromEnum(Operation::values);

            private final String serializedName;

            Operation(String serializedName) {
                this.serializedName = serializedName;
            }

            @Override
            public String getSerializedName() {
                return serializedName;
            }
        }
    }

    /**
     * Inside {@code zone}, always answer {@code replacement} — the strongest of
     * the biome-replacement variants: it wins over partial and full
     * replacements and does not ask what the base source said. With an
     * {@code always} zone it replaces the dimension's biomes wholesale.
     * @since 3.2.0
     */
    record ForceBiomePlacement(List<ResourceKey<Level>> dimensions, int priority, LoadPredicate predicate,
                               ResourceKey<Biome> replacement, BiomeZone zone)
            implements WorldgenInjection {
        public ForceBiomePlacement {
            dimensions = List.copyOf(dimensions);
            predicate = predicate == null ? LoadPredicate.ALWAYS : predicate;
            Objects.requireNonNull(replacement, "replacement");
            zone = zone == null ? new BiomeZone.Always() : zone;
        }

        /** Payload codec (no {@code "type"} field). @since 3.2.0 */
        public static final MapCodec<ForceBiomePlacement> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).listOf().fieldOf("dimensions").forGetter(ForceBiomePlacement::dimensions),
                IsekaiCodecs.optionalField("priority", Codec.INT, 0).forGetter(ForceBiomePlacement::priority),
                IsekaiCodecs.optionalField("predicate", LoadPredicate.CODEC, LoadPredicate.ALWAYS).forGetter(ForceBiomePlacement::predicate),
                ResourceKey.codec(Registries.BIOME).fieldOf("replacement").forGetter(ForceBiomePlacement::replacement),
                IsekaiCodecs.optionalField("zone", BiomeZone.CODEC, new BiomeZone.Always()).forGetter(ForceBiomePlacement::zone))
                .apply(i, ForceBiomePlacement::new));
    }

    /**
     * Where the base biome matches {@code targets} <em>and</em> {@code zone}
     * holds, answer {@code replacement} instead. The zone chooses the share:
     * a noise threshold paints a fraction of the target biome, a climate zone
     * only its warm half, a height band only its underground part.
     * @since 3.2.0
     */
    record ReplaceBiomePartially(List<ResourceKey<Level>> dimensions, int priority, LoadPredicate predicate,
                                 BiomeSelection targets, ResourceKey<Biome> replacement, BiomeZone zone)
            implements WorldgenInjection {
        public ReplaceBiomePartially {
            dimensions = List.copyOf(dimensions);
            predicate = predicate == null ? LoadPredicate.ALWAYS : predicate;
            Objects.requireNonNull(targets, "targets");
            Objects.requireNonNull(replacement, "replacement");
            zone = zone == null ? new BiomeZone.Always() : zone;
        }

        /** Payload codec (no {@code "type"} field). @since 3.2.0 */
        public static final MapCodec<ReplaceBiomePartially> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).listOf().fieldOf("dimensions").forGetter(ReplaceBiomePartially::dimensions),
                IsekaiCodecs.optionalField("priority", Codec.INT, 0).forGetter(ReplaceBiomePartially::priority),
                IsekaiCodecs.optionalField("predicate", LoadPredicate.CODEC, LoadPredicate.ALWAYS).forGetter(ReplaceBiomePartially::predicate),
                BiomeSelection.CODEC.fieldOf("targets").forGetter(ReplaceBiomePartially::targets),
                ResourceKey.codec(Registries.BIOME).fieldOf("replacement").forGetter(ReplaceBiomePartially::replacement),
                IsekaiCodecs.optionalField("zone", BiomeZone.CODEC, new BiomeZone.Always()).forGetter(ReplaceBiomePartially::zone))
                .apply(i, ReplaceBiomePartially::new));
    }

    /**
     * Every occurrence of the selected biomes becomes {@code replacement}.
     * The replaced biomes stay in the dimension's possible-biome set (feature
     * sorting and biome lookup keep seeing them); they simply never win a
     * position any more.
     * @since 3.2.0
     */
    record ReplaceBiomeFully(List<ResourceKey<Level>> dimensions, int priority, LoadPredicate predicate,
                             BiomeSelection targets, ResourceKey<Biome> replacement)
            implements WorldgenInjection {
        public ReplaceBiomeFully {
            dimensions = List.copyOf(dimensions);
            predicate = predicate == null ? LoadPredicate.ALWAYS : predicate;
            Objects.requireNonNull(targets, "targets");
            Objects.requireNonNull(replacement, "replacement");
        }

        /** Payload codec (no {@code "type"} field). @since 3.2.0 */
        public static final MapCodec<ReplaceBiomeFully> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).listOf().fieldOf("dimensions").forGetter(ReplaceBiomeFully::dimensions),
                IsekaiCodecs.optionalField("priority", Codec.INT, 0).forGetter(ReplaceBiomeFully::priority),
                IsekaiCodecs.optionalField("predicate", LoadPredicate.CODEC, LoadPredicate.ALWAYS).forGetter(ReplaceBiomeFully::predicate),
                BiomeSelection.CODEC.fieldOf("targets").forGetter(ReplaceBiomeFully::targets),
                ResourceKey.codec(Registries.BIOME).fieldOf("replacement").forGetter(ReplaceBiomeFully::replacement))
                .apply(i, ReplaceBiomeFully::new));
    }

    /**
     * Add climate points to a dimension's multi-noise biome source. Points are
     * appended to the source's climate table and the lookup index is rebuilt,
     * so a new point wins exactly the climate region vanilla's own fitness
     * comparison gives it. When the source is not multi-noise the declaration
     * is logged and skipped; when a shared preset backs the source, the preset
     * itself is extended and every dimension using that preset sees the new
     * points (logged at apply time).
     * @since 3.2.0
     */
    record AddBiomePoints(List<ResourceKey<Level>> dimensions, int priority, LoadPredicate predicate,
                          List<ClimatePointEntry> points)
            implements WorldgenInjection {
        public AddBiomePoints {
            dimensions = List.copyOf(dimensions);
            predicate = predicate == null ? LoadPredicate.ALWAYS : predicate;
            points = List.copyOf(points);
        }

        /** Payload codec (no {@code "type"} field). @since 3.2.0 */
        public static final MapCodec<AddBiomePoints> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceKey.codec(Registries.DIMENSION).listOf().fieldOf("dimensions").forGetter(AddBiomePoints::dimensions),
                IsekaiCodecs.optionalField("priority", Codec.INT, 0).forGetter(AddBiomePoints::priority),
                IsekaiCodecs.optionalField("predicate", LoadPredicate.CODEC, LoadPredicate.ALWAYS).forGetter(AddBiomePoints::predicate),
                ClimatePointEntry.CODEC.listOf().fieldOf("points").forGetter(AddBiomePoints::points))
                .apply(i, AddBiomePoints::new));

        /** One climate-table row: a parameter point and the biome it selects. @since 3.2.0 */
        public record ClimatePointEntry(Climate.ParameterPoint point, ResourceKey<Biome> biome) {
            public ClimatePointEntry {
                Objects.requireNonNull(point, "point");
                Objects.requireNonNull(biome, "biome");
            }

            /** Codec over {@code point} + {@code biome} fields. @since 3.2.0 */
            public static final Codec<ClimatePointEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Climate.ParameterPoint.CODEC.fieldOf("point").forGetter(ClimatePointEntry::point),
                    ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(ClimatePointEntry::biome))
                    .apply(i, ClimatePointEntry::new));
        }
    }
}
