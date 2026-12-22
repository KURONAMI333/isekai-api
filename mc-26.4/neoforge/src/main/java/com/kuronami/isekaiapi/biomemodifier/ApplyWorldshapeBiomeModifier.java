package com.kuronami.isekaiapi.biomemodifier;

import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.kuronami.isekaiapi.biomemodifier.phase.BiomeMatcher;
import com.kuronami.isekaiapi.platform.BiomeEditSink;
import com.kuronami.isekaiapi.platform.neoforge.NeoForgeBiomeEditSink;
import com.kuronami.isekaiapi.registry.DeprecatedInlineCodec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import org.jetbrains.annotations.ApiStatus;

/**
 * Applies an entire Isekai {@link WorldshapeDescriptor} to matching biomes via a single
 * {@link BiomeModifier} entry. Datapack consumers reference this through
 * {@code data/<ns>/neoforge/biome_modifier/foo.json} with:
 *
 * <pre>{@code
 * {
 *   "type": "isekai_api:apply_worldshape",
 *   "worldshape": { ... full WorldshapeDescriptor JSON ... }
 * }
 * }</pre>
 *
 * <p>The orchestration in {@link #modify} stays small: filter the biome via
 * {@link BiomeMatcher}, open a {@link NeoForgeBiomeEditSink} over NeoForge's builder, and hand
 * the phase to {@link WorldshapeApplier} — the loader-independent sequence that owns the
 * actual work. This class is an entry adapter: the JSON type, the biome filter, and the
 * builder-to-sink bridge. Nothing in it computes what a worldshape does.
 *
 * <p>Biome scoping (the descriptor's {@code applies_to}) is biome-keyed only, because a
 * biome is reusable across dimensions. Dimension scoping is applied by the phases instead:
 * feature additions carry {@code isekai_api:dimension_guard}, feature removals are recorded
 * here and dropped per dimension at decoration time
 * ({@code com.kuronami.isekaiapi.impl.DimensionFeatureScope}), and structure exclusions veto
 * at generation-point search. Mob spawns are recorded as a per-(dimension, biome) rule
 * ({@code com.kuronami.isekaiapi.impl.MobSpawnScope}) and enforced at spawn time; carvers are
 * recorded the same way ({@code com.kuronami.isekaiapi.impl.CarverScope}) and applied at
 * carve time.
 */
@ApiStatus.Internal
public record ApplyWorldshapeBiomeModifier(WorldshapeDescriptor worldshape) implements BiomeModifier {

    public static final MapCodec<ApplyWorldshapeBiomeModifier> MAP_CODEC = DeprecatedInlineCodec.warnOnDecode(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    WorldshapeDescriptor.CODEC.fieldOf("worldshape").forGetter(ApplyWorldshapeBiomeModifier::worldshape)
            ).apply(i, ApplyWorldshapeBiomeModifier::new)),
            "isekai_api:apply_worldshape (inline) is deprecated — declare the worldshape once under "
            + "data/<ns>/isekai/worldshape/<name>.json and use isekai_api:apply_worldshape_ref instead. "
            + "The inline form keeps working for now.");

    @Override
    public void modify(net.minecraft.core.RegistryAccess registryAccess, Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (!BiomeMatcher.matches(worldshape, biome)) {
            return;
        }
        // Biome key drives the per-biome scoping of ore re-injection in ADD — without it,
        // every matched biome would receive every snapshot ore (incl. modded ores).
        ResourceKey<Biome> biomeKey = biome.unwrapKey().orElse(null);
        BiomeEditSink sink = new NeoForgeBiomeEditSink(builder);
        switch (phase) {
            case REMOVE -> WorldshapeApplier.applyRemove(worldshape, biomeKey, sink);
            case ADD -> WorldshapeApplier.applyAdd(worldshape, biomeKey, sink);
            case MODIFY -> WorldshapeApplier.applyModify(worldshape, biome, sink);
            default -> { /* BEFORE_EVERYTHING / AFTER_EVERYTHING — no-op */ }
        }
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return IsekaiBiomeModifiers.APPLY_WORLDSHAPE.get();
    }
}
