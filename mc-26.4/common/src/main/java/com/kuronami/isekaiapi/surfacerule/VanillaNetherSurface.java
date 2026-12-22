package com.kuronami.isekaiapi.surfacerule;

import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import net.minecraft.world.level.levelgen.VerticalAnchor;

import org.jetbrains.annotations.ApiStatus;

/**
 * The vanilla nether surface-rule tree, rebuilt from runtime worldgen factories only.
 *
 * <p>The companion of {@link VanillaOverworldSurface} for {@code minecraft:the_nether}: the
 * nether's surface (bedrock floor/roof, netherrack, basalt deltas, soul sand valleys, lava
 * sea, warped/crimson nylium, nether-wastes soul sand and gravel) is normally a ~450-line
 * inline block in {@code data/minecraft/worldgen/noise_settings/nether.json}. Rebuilding it
 * here lets a consumer's {@code noise_settings} say
 * {@code "surface_rule": {"type": "isekai_api:vanilla_nether_surface"}} instead of copying
 * that JSON.
 *
 * <p>The tree is a faithful port of {@code SurfaceRuleData.nether()} (1.21.1); only symbol
 * changes are applied: the block-state constants are inlined via {@link #state(Block)}.
 * It is stateless and built lazily on first use (26.2 biome conditions resolve holders
 * through a getter), so it is safe inside a replaced
 * {@code minecraft:nether} noise_settings.
 * @since 3.0.0
 */
@ApiStatus.Internal
public final class VanillaNetherSurface {

    private VanillaNetherSurface() {}

    /** Built once per server (the tree is immutable), lazily — 26.2 biome conditions resolve
     *  holders through the live biome registry, so the tree is built against the running
     *  server and rebuilt when a different server takes over this JVM. */
    private static MaterialRule TREE;
    private static Object treeServer;

    /** @return the vanilla nether surface-rule tree (cached, immutable). */
    public static MaterialRule tree() {
        var server = IsekaiPlatforms.get().currentServer();
        synchronized (VanillaNetherSurface.class) {
            if (TREE == null || treeServer != server) {
                TREE = buildTree(liveBiomes());
                treeServer = server;
            }
            return TREE;
        }
    }

    /** Build the tree against a fixed biome getter (unit tests pass a vanilla lookup). */
    static MaterialRule buildTree(HolderGetter<Biome> biomes) {
        return nether(biomes);
    }

    private static MaterialCondition isBiome(HolderGetter<Biome> biomes, ResourceKey<Biome>... keys) {
        return MaterialRules.isBiome(biomes, keys);
    }

    /** 26.2 {@code isBiome} takes a HolderGetter; resolve against the running server's registry. */
    private static HolderGetter<Biome> liveBiomes() {
        return new HolderGetter<>() {
            @Override
            public java.util.Optional<net.minecraft.core.Holder.Reference<Biome>> get(ResourceKey<Biome> key) {
                var server = IsekaiPlatforms.get().currentServer();
                if (server == null) {
                    return java.util.Optional.empty();
                }
                return server.registryAccess().lookupOrThrow(Registries.BIOME).get(key);
            }

            @Override
            public java.util.Optional<net.minecraft.core.HolderSet.Named<Biome>> get(net.minecraft.tags.TagKey<Biome> tag) {
                var server = IsekaiPlatforms.get().currentServer();
                if (server == null) {
                    return java.util.Optional.empty();
                }
                return server.registryAccess().lookupOrThrow(Registries.BIOME).get(tag);
            }
        };
    }

    private static MaterialRule state(Block block) {
        return MaterialRules.state(block.defaultBlockState());
    }

    private static MaterialRule nether(HolderGetter<Biome> biomes) {
        MaterialRule bedrock = state(Blocks.BEDROCK);
        MaterialRule netherrack = state(Blocks.NETHERRACK);
        MaterialRule basalt = state(Blocks.BASALT);
        MaterialRule blackstone = state(Blocks.BLACKSTONE);
        MaterialRule soulSand = state(Blocks.SOUL_SAND);
        MaterialRule soulSoil = state(Blocks.SOUL_SOIL);
        MaterialRule gravel = state(Blocks.GRAVEL);
        MaterialRule lava = state(Blocks.LAVA);
        MaterialRule warpedWartBlock = state(Blocks.WARPED_WART_BLOCK);
        MaterialRule warpedNylium = state(Blocks.WARPED_NYLIUM);
        MaterialRule netherWartBlock = state(Blocks.NETHER_WART_BLOCK);
        MaterialRule crimsonNylium = state(Blocks.CRIMSON_NYLIUM);

        MaterialCondition below31 = MaterialRules.yBlockCheck(VerticalAnchor.absolute(31), 0);
        MaterialCondition below32 = MaterialRules.yBlockCheck(VerticalAnchor.absolute(32), 0);
        MaterialCondition above30 = MaterialRules.yStartCheck(VerticalAnchor.absolute(30), 0);
        MaterialCondition below35 = MaterialRules.not(
                MaterialRules.yStartCheck(VerticalAnchor.absolute(35), 0));
        MaterialCondition belowTop5 = MaterialRules.yBlockCheck(VerticalAnchor.belowTop(5), 0);
        MaterialCondition hole = MaterialRules.hole();
        MaterialCondition soulSandLayer = MaterialRules.noiseCondition2d(Noises.SOUL_SAND_LAYER, -0.012);
        MaterialCondition gravelLayer = MaterialRules.noiseCondition2d(Noises.GRAVEL_LAYER, -0.012);
        MaterialCondition patch = MaterialRules.noiseCondition2d(Noises.PATCH, -0.012);
        MaterialCondition netherrackNoise = MaterialRules.noiseCondition2d(Noises.NETHERRACK, 0.54);
        MaterialCondition netherWartNoise = MaterialRules.noiseCondition2d(Noises.NETHER_WART, 1.17);
        MaterialCondition stateSelector = MaterialRules.noiseCondition2d(Noises.NETHER_STATE_SELECTOR, 0.0);

        MaterialRule gravelPatch = MaterialRules.ifTrue(
                patch, MaterialRules.ifTrue(above30, MaterialRules.ifTrue(below35, gravel)));

        return MaterialRules.sequence(
                MaterialRules.ifTrue(
                        MaterialRules.verticalGradient("bedrock_floor", VerticalAnchor.bottom(), VerticalAnchor.aboveBottom(5)),
                        bedrock),
                MaterialRules.ifTrue(
                        MaterialRules.not(MaterialRules.verticalGradient("bedrock_roof",
                                VerticalAnchor.belowTop(5), VerticalAnchor.top())),
                        bedrock),
                MaterialRules.ifTrue(belowTop5, netherrack),
                MaterialRules.ifTrue(
                        isBiome(biomes, Biomes.BASALT_DELTAS),
                        MaterialRules.sequence(
                                MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, true, CaveSurface.CEILING), basalt),
                                MaterialRules.ifTrue(
                                        MaterialRules.stoneDepthCheck(0, true, CaveSurface.FLOOR),
                                        MaterialRules.sequence(
                                                gravelPatch,
                                                MaterialRules.ifTrue(stateSelector, basalt),
                                                blackstone)))),
                MaterialRules.ifTrue(
                        isBiome(biomes, Biomes.SOUL_SAND_VALLEY),
                        MaterialRules.sequence(
                                MaterialRules.ifTrue(
                                        MaterialRules.stoneDepthCheck(0, true, CaveSurface.CEILING),
                                        MaterialRules.sequence(
                                                MaterialRules.ifTrue(stateSelector, soulSand), soulSoil)),
                                MaterialRules.ifTrue(
                                        MaterialRules.stoneDepthCheck(0, true, CaveSurface.FLOOR),
                                        MaterialRules.sequence(
                                                gravelPatch,
                                                MaterialRules.ifTrue(stateSelector, soulSand), soulSoil)))),
                MaterialRules.ifTrue(
                        MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR),
                        MaterialRules.sequence(
                                MaterialRules.ifTrue(
                                        MaterialRules.not(below32),
                                        MaterialRules.ifTrue(hole, lava)),
                                MaterialRules.ifTrue(
                                        isBiome(biomes, Biomes.WARPED_FOREST),
                                        MaterialRules.ifTrue(
                                                MaterialRules.not(netherrackNoise),
                                                MaterialRules.ifTrue(
                                                        below31,
                                                        MaterialRules.sequence(
                                                                MaterialRules.ifTrue(netherWartNoise, warpedWartBlock),
                                                                warpedNylium)))),
                                MaterialRules.ifTrue(
                                        isBiome(biomes, Biomes.CRIMSON_FOREST),
                                        MaterialRules.ifTrue(
                                                MaterialRules.not(netherrackNoise),
                                                MaterialRules.ifTrue(
                                                        below31,
                                                        MaterialRules.sequence(
                                                                MaterialRules.ifTrue(netherWartNoise, netherWartBlock),
                                                                crimsonNylium)))))),
                MaterialRules.ifTrue(
                        isBiome(biomes, Biomes.NETHER_WASTES),
                        MaterialRules.sequence(
                                MaterialRules.ifTrue(
                                        MaterialRules.stoneDepthCheck(0, true, CaveSurface.FLOOR),
                                        MaterialRules.ifTrue(
                                                soulSandLayer,
                                                MaterialRules.sequence(
                                                        MaterialRules.ifTrue(
                                                                MaterialRules.not(hole),
                                                                MaterialRules.ifTrue(above30,
                                                                        MaterialRules.ifTrue(below35, soulSand))),
                                                        netherrack))),
                                MaterialRules.ifTrue(
                                        MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR),
                                        MaterialRules.ifTrue(
                                                below31,
                                                MaterialRules.ifTrue(
                                                        below35,
                                                        MaterialRules.ifTrue(
                                                                gravelLayer,
                                                                MaterialRules.sequence(
                                                                        MaterialRules.ifTrue(below32, gravel),
                                                                        MaterialRules.ifTrue(
                                                                                MaterialRules.not(hole), gravel)))))))),
                netherrack);
    }
}
