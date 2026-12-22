package com.kuronami.isekaiapi.impl;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.query.DimensionProfile;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.material.Fluid;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jetbrains.annotations.ApiStatus;

/**
 * Builds {@link DimensionProfile}s from the datapack's {@code LevelStem} registry.
 *
 * <p>Deliberately registry-based rather than {@code ServerLevel}-based: NeoForge applies biome
 * modifiers (and therefore Isekai's remap) before {@code ServerAboutToStartEvent}, when no
 * level is loaded yet. The {@code LevelStem} entries are already decoded at that point, so a
 * profile — and the nether's real {@code 0..255} envelope — is available for the first
 * modifier pass instead of after the world has been created.
 */
@ApiStatus.Internal
public final class DimensionProfiles {

    private DimensionProfiles() {}

    /** Read every {@code LevelStem} into a dimension-keyed profile map. */
    public static Map<ResourceKey<Level>, DimensionProfile> scan(MinecraftServer server) {
        Map<ResourceKey<Level>, DimensionProfile> out = new HashMap<>();
        var stems = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM);
        stems.listElements().forEach(ref -> {
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, ref.key().identifier());
            from(dimension, ref.value()).ifPresent(profile -> out.put(dimension, profile));
        });
        return Map.copyOf(out);
    }

    /**
     * Build one profile from a decoded level stem.
     *
     * <p>Empty when the stem's dimension type is a {@code Holder.direct} with no registry key:
     * {@link DimensionProfile} is keyed by that type, and throwing here would stop server start
     * over a dimension Isekai only reads. Such a dimension is left out of the profile map and
     * logged once per scan instead.
     */
    public static Optional<DimensionProfile> from(ResourceKey<Level> dimension, LevelStem stem) {
        Optional<ResourceKey<DimensionType>> typeKey = stem.type().unwrapKey();
        if (typeKey.isEmpty()) {
            IsekaiApi.LOGGER.warn("[Isekai] dimension {} uses an inline dimension_type without a "
                    + "registry key; it is excluded from the dimension profile map",
                    dimension.identifier());
            return Optional.empty();
        }
        DimensionType type = stem.type().value();
        // 26.4 removed default_block from NoiseGeneratorSettings: the fill lives at the end of
        // the material rule now, so the profile has no block to report.
        Optional<Block> defaultBlock = Optional.empty();
        Optional<Fluid> defaultFluid = Optional.empty();
        int seaLevel = DimensionProfile.UNKNOWN_SEA_LEVEL;
        if (stem.generator() instanceof NoiseBasedChunkGenerator noise) {
            var settings = noise.generatorSettings().value();
            seaLevel = settings.seaLevel();
            defaultFluid = Optional.of(settings.defaultFluid().getFluidState().getType());
        }
        return Optional.of(new DimensionProfile(
                dimension,
                typeKey.get(),
                type.minY(),
                type.height(),
                type.logicalHeight(),
                type.hasCeiling(),
                type.hasSkyLight(),
                attr(type.attributes(), EnvironmentAttributes.WATER_EVAPORATES, false),
                false,
                type.coordinateScale(),
                type.ambientLight(),
                attr(type.attributes(), EnvironmentAttributes.BED_RULE, EnvironmentAttributes.BED_RULE.defaultValue()).canSetSpawn() != BedRule.Rule.NEVER,
                attr(type.attributes(), EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, false),
                !attr(type.attributes(), EnvironmentAttributes.PIGLINS_ZOMBIFY, false),
                attr(type.attributes(), EnvironmentAttributes.CAN_START_RAID, false),
                seaLevel,
                defaultBlock,
                defaultFluid));
    }

    /**
     * Read a constant dimension-type attribute, or {@code fallback} when the type does not
     * carry it. 26.x moved ultraWarm/natural/bedWorks/... off {@code DimensionType} into its
     * {@link EnvironmentAttributeMap}; {@code natural} has no attribute equivalent and reads
     * {@code false} for every dimension on 26.2.
     */
    private static <V> V attr(EnvironmentAttributeMap map, EnvironmentAttribute<V> attribute, V fallback) {
        var entry = map.get(attribute);
        return entry == null ? fallback : entry.applyModifier(fallback);
    }
}
