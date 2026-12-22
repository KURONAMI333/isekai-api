package com.kuronami.isekaiapi.surfacerule;

import com.google.common.collect.ImmutableList;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseRouterData;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import net.minecraft.world.level.levelgen.VerticalAnchor;

import java.util.List;

import org.jetbrains.annotations.ApiStatus;

/**
 * The vanilla overworld surface-rule tree, rebuilt from runtime worldgen factories only
 * ({@link MaterialRules}, {@link Noises}, {@link VerticalAnchor}, {@link Biomes}, {@link Blocks}).
 *
 * <p>This is the same tree Mojang authors in {@code net.minecraft.data.worldgen.material.OverworldMaterialRules}
 * — but that class lives in the {@code net.minecraft.data} (datagen) package, which is not a
 * guaranteed part of a running server's classpath, and it only exists to <em>emit</em> the
 * expanded 30&nbsp;KB {@code surface_rule} JSON baked into {@code overworld.json} at data-gen
 * time. Reconstructing it here from the always-present {@code net.minecraft.world.level.levelgen}
 * factories lets {@link VanillaOverworldSurfaceRule} hand a consumer the exact vanilla overworld
 * surface as a single {@code isekai_api:vanilla_overworld_surface} rule, with no per-consumer
 * copy of that JSON and no dependency on the datagen package.
 *
 * <p>The tree is stateless; it is built lazily on first use because 26.2 biome conditions
 * resolve holders through a getter. It is safe to use inside a replaced
 * {@code minecraft:overworld} noise_settings — unlike reading the loaded
 * overworld rule back out of the registry, which would recurse into itself.
 */
@ApiStatus.Internal
public final class VanillaOverworldSurface {

    private VanillaOverworldSurface() {}

    /** Built once per server (the tree is immutable), lazily — 26.2 biome conditions resolve
     *  holders through the live biome registry, so the tree is built against the running
     *  server and rebuilt when a different server takes over this JVM. */
    private static MaterialRule TREE;
    private static MaterialRule TREE_NO_DEFAULT_STONE;
    private static Object treeServer;

    /** @return the vanilla overworld surface-rule tree (cached, immutable). */
    public static MaterialRule tree() {
        return tree(true);
    }

    /** @return the vanilla overworld surface-rule tree, optionally without its trailing stone fill. */
    public static MaterialRule tree(boolean includeDefaultStone) {
        var server = IsekaiPlatforms.get().currentServer();
        synchronized (VanillaOverworldSurface.class) {
            if (treeServer != server) {
                TREE = null;
                TREE_NO_DEFAULT_STONE = null;
                treeServer = server;
            }
            if (includeDefaultStone) {
                if (TREE == null) {
                    TREE = buildTree(liveBiomes(), server == null ? null : server.registryAccess().lookupOrThrow(Registries.DENSITY_FUNCTION), true);
                }
                return TREE;
            }
            if (TREE_NO_DEFAULT_STONE == null) {
                TREE_NO_DEFAULT_STONE = buildTree(liveBiomes(), server == null ? null : server.registryAccess().lookupOrThrow(Registries.DENSITY_FUNCTION), false);
            }
            return TREE_NO_DEFAULT_STONE;
        }
    }

    /** Build the tree against fixed getters (unit tests pass a vanilla lookup). */
    static MaterialRule buildTree(HolderGetter<Biome> biomes, HolderGetter<DensityFunction> functions) {
        return buildTree(biomes, functions, true);
    }

    /** Build the tree with or without the trailing unconditional stone fill. */
    static MaterialRule buildTree(HolderGetter<Biome> biomes, HolderGetter<DensityFunction> functions,
                                  boolean includeDefaultStone) {
        return overworldLike(biomes, functions, true, false, true, includeDefaultStone);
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

    private static MaterialCondition surfaceNoiseAbove(double value) {
        return MaterialRules.noiseCondition2d(Noises.SURFACE, value / 8.25, Double.MAX_VALUE);
    }

    /**
     * Faithful port of the vanilla 26.4 overworld material rules. Only symbol changes vs. vanilla:
     * the block-state constants are inlined via {@link #state(Block)} instead of static fields.
     */
    private static MaterialRule overworldLike(HolderGetter<Biome> biomes, HolderGetter<DensityFunction> functions, boolean aboveGround, boolean bedrockRoof, boolean bedrockFloor, boolean includeDefaultStone) {
        MaterialRule air = state(Blocks.AIR);
        MaterialRule bedrock = state(Blocks.BEDROCK);
        MaterialRule whiteTerracotta = state(Blocks.DYED_TERRACOTTA.white());
        MaterialRule orangeTerracotta = state(Blocks.DYED_TERRACOTTA.orange());
        MaterialRule terracotta = state(Blocks.TERRACOTTA);
        MaterialRule redSand = state(Blocks.RED_SAND);
        MaterialRule redSandstone = state(Blocks.RED_SANDSTONE);
        MaterialRule stone = state(Blocks.STONE);
        MaterialRule deepslate = state(Blocks.DEEPSLATE);
        MaterialRule dirt = state(Blocks.DIRT);
        MaterialRule podzol = state(Blocks.PODZOL);
        MaterialRule coarseDirt = state(Blocks.COARSE_DIRT);
        MaterialRule mycelium = state(Blocks.MYCELIUM);
        MaterialRule grassBlock = state(Blocks.GRASS_BLOCK);
        MaterialRule calcite = state(Blocks.CALCITE);
        MaterialRule gravel = state(Blocks.GRAVEL);
        MaterialRule sand = state(Blocks.SAND);
        MaterialRule sandstone = state(Blocks.SANDSTONE);
        MaterialRule packedIce = state(Blocks.PACKED_ICE);
        MaterialRule snowBlock = state(Blocks.SNOW_BLOCK);
        MaterialRule mud = state(Blocks.MUD);
        MaterialRule powderSnow = state(Blocks.POWDER_SNOW);
        MaterialRule ice = state(Blocks.ICE);
        MaterialRule water = state(Blocks.WATER);
        MaterialRule cinnabar = state(Blocks.CINNABAR);
        MaterialRule sulfur = state(Blocks.SULFUR);

        MaterialCondition yBelow97 = MaterialRules.yBlockCheck(VerticalAnchor.absolute(97), 2);
        MaterialCondition yBelow256 = MaterialRules.yBlockCheck(VerticalAnchor.absolute(256), 0);
        MaterialCondition yStart63 = MaterialRules.yStartCheck(VerticalAnchor.absolute(63), -1);
        MaterialCondition yStart74 = MaterialRules.yStartCheck(VerticalAnchor.absolute(74), 1);
        MaterialCondition yBelow60 = MaterialRules.yBlockCheck(VerticalAnchor.absolute(60), 0);
        MaterialCondition yBelow62 = MaterialRules.yBlockCheck(VerticalAnchor.absolute(62), 0);
        MaterialCondition yBelow63 = MaterialRules.yBlockCheck(VerticalAnchor.absolute(63), 0);
        MaterialCondition waterM1 = MaterialRules.waterBlockCheck(-1, 0);
        MaterialCondition waterStartM6 = MaterialRules.waterStartCheck(-6, -1);
        MaterialCondition hole = MaterialRules.hole();
        MaterialCondition frozenOcean = isBiome(biomes, Biomes.FROZEN_OCEAN, Biomes.DEEP_FROZEN_OCEAN);
        MaterialCondition steep = MaterialRules.steep();

        MaterialRule grassSurface = MaterialRules.sequence(MaterialRules.ifTrue(waterM1, grassBlock), dirt);
        MaterialRule sandSurface = MaterialRules.sequence(MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, false, CaveSurface.CEILING), sandstone), sand);
        MaterialRule gravelSurface = MaterialRules.sequence(MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, false, CaveSurface.CEILING), stone), gravel);
        MaterialCondition beachBiomes = isBiome(biomes, Biomes.WARM_OCEAN, Biomes.BEACH, Biomes.SNOWY_BEACH);
        MaterialCondition desert = isBiome(biomes, Biomes.DESERT);

        MaterialRule sulfurCaveBands = MaterialRules.sequence(
            MaterialRules.ifTrue(MaterialRules.noiseCondition3d(Noises.SULFUR_CAVE_GRADIENT, -0.4F, -0.1F), cinnabar),
            MaterialRules.ifTrue(MaterialRules.noiseCondition3d(Noises.SULFUR_CAVE_GRADIENT, 0.0, 0.4F), sulfur),
            MaterialRules.ifTrue(MaterialRules.noiseCondition3d(Noises.SULFUR_CAVE_GRADIENT, 0.4F), cinnabar)
        );

        MaterialRule iceCaveBands = MaterialRules.sequence(
            MaterialRules.ifTrue(MaterialRules.noiseCondition3d(Noises.ICE_CAVE_GRADIENT, -0.6F, -0.5), calcite),
            MaterialRules.ifTrue(MaterialRules.noiseCondition3d(Noises.ICE_CAVE_GRADIENT, -0.5, 0.2F), packedIce),
            MaterialRules.ifTrue(MaterialRules.noiseCondition3d(Noises.ICE_CAVE_GRADIENT, 0.2F, 0.3F), calcite),
            MaterialRules.ifTrue(MaterialRules.noiseCondition3d(Noises.ICE_CAVE_GRADIENT, 0.3F, 0.5), packedIce),
            MaterialRules.ifTrue(MaterialRules.noiseCondition3d(Noises.ICE_CAVE_GRADIENT, 0.5, 0.7F), calcite)
        );

        MaterialRule stonyAndDesert = MaterialRules.sequence(
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.STONY_PEAKS),
                MaterialRules.sequence(MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.CALCITE, -0.0125, 0.0125), calcite), stone)
            ),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.STONY_SHORE),
                MaterialRules.sequence(MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.GRAVEL, -0.05, 0.05), gravelSurface), stone)
            ),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.WINDSWEPT_HILLS), MaterialRules.ifTrue(surfaceNoiseAbove(1.0), stone)),
            MaterialRules.ifTrue(beachBiomes, sandSurface),
            MaterialRules.ifTrue(desert, sandSurface),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.DRIPSTONE_CAVES), stone),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.SULFUR_CAVES), MaterialRules.sequence(sulfurCaveBands, stone)),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.ICE_CAVES), MaterialRules.sequence(iceCaveBands, stone)),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.MANGROVE_SWAMP), mud)
        );
        MaterialRule powderSnow45 = MaterialRules.ifTrue(
            MaterialRules.noiseCondition2d(Noises.POWDER_SNOW, 0.45, 0.58), MaterialRules.ifTrue(waterM1, powderSnow)
        );
        MaterialRule powderSnow35 = MaterialRules.ifTrue(
            MaterialRules.noiseCondition2d(Noises.POWDER_SNOW, 0.35, 0.6), MaterialRules.ifTrue(waterM1, powderSnow)
        );
        MaterialRule highSurface = MaterialRules.sequence(
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.FROZEN_PEAKS),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(steep, packedIce),
                    MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.PACKED_ICE, -0.5, 0.2), packedIce),
                    MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.ICE, -0.0625, 0.025), ice),
                    MaterialRules.ifTrue(waterM1, snowBlock)
                )
            ),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.SNOWY_SLOPES),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(steep, stone),
                    powderSnow45,
                    MaterialRules.ifTrue(waterM1, snowBlock)
                )
            ),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.JAGGED_PEAKS), stone),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.GROVE), MaterialRules.sequence(powderSnow45, dirt)),
            stonyAndDesert,
            MaterialRules.ifTrue(isBiome(biomes, Biomes.WINDSWEPT_SAVANNA), MaterialRules.ifTrue(surfaceNoiseAbove(1.75), stone)),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.WINDSWEPT_GRAVELLY_HILLS),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(surfaceNoiseAbove(2.0), gravelSurface),
                    MaterialRules.ifTrue(surfaceNoiseAbove(1.0), stone),
                    MaterialRules.ifTrue(surfaceNoiseAbove(-1.0), dirt),
                    gravelSurface
                )
            ),
            dirt
        );
        MaterialRule midSurface = MaterialRules.sequence(
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.FROZEN_PEAKS),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(steep, packedIce),
                    MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.PACKED_ICE, 0.0, 0.2), packedIce),
                    MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.ICE, 0.0, 0.025), ice),
                    MaterialRules.ifTrue(waterM1, snowBlock)
                )
            ),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.SNOWY_SLOPES),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(steep, stone),
                    powderSnow35,
                    MaterialRules.ifTrue(waterM1, snowBlock)
                )
            ),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.JAGGED_PEAKS),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(steep, stone), MaterialRules.ifTrue(waterM1, snowBlock)
                )
            ),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.GROVE),
                MaterialRules.sequence(powderSnow35, MaterialRules.ifTrue(waterM1, snowBlock))
            ),
            stonyAndDesert,
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.WINDSWEPT_SAVANNA),
                MaterialRules.sequence(MaterialRules.ifTrue(surfaceNoiseAbove(1.75), stone), MaterialRules.ifTrue(surfaceNoiseAbove(-0.5), coarseDirt))
            ),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.WINDSWEPT_GRAVELLY_HILLS),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(surfaceNoiseAbove(2.0), gravelSurface),
                    MaterialRules.ifTrue(surfaceNoiseAbove(1.0), stone),
                    MaterialRules.ifTrue(surfaceNoiseAbove(-1.0), grassSurface),
                    gravelSurface
                )
            ),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA),
                MaterialRules.sequence(MaterialRules.ifTrue(surfaceNoiseAbove(1.75), coarseDirt), MaterialRules.ifTrue(surfaceNoiseAbove(-0.95), podzol))
            ),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.ICE_SPIKES), MaterialRules.ifTrue(waterM1, snowBlock)),
            MaterialRules.ifTrue(isBiome(biomes, Biomes.MUSHROOM_FIELDS), mycelium),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.DAPPLED_FOREST),
                MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.SMALL_PATCH, 1.2F), coarseDirt)
            ),
            grassSurface
        );
        MaterialCondition surfaceNoiseLow = MaterialRules.noiseCondition2d(Noises.SURFACE, -0.909, -0.5454);
        MaterialCondition surfaceNoiseMid = MaterialRules.noiseCondition2d(Noises.SURFACE, -0.1818, 0.1818);
        MaterialCondition surfaceNoiseHigh = MaterialRules.noiseCondition2d(Noises.SURFACE, 0.5454, 0.909);
        MaterialRule body = MaterialRules.sequence(
            MaterialRules.ifTrue(
                MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(
                        isBiome(biomes, Biomes.WOODED_BADLANDS),
                        MaterialRules.ifTrue(
                            yBelow97,
                            MaterialRules.sequence(
                                MaterialRules.ifTrue(surfaceNoiseLow, coarseDirt),
                                MaterialRules.ifTrue(surfaceNoiseMid, coarseDirt),
                                MaterialRules.ifTrue(surfaceNoiseHigh, coarseDirt),
                                grassSurface
                            )
                        )
                    ),
                    MaterialRules.ifTrue(
                        isBiome(biomes, Biomes.SWAMP),
                        MaterialRules.ifTrue(
                            yBelow62,
                            MaterialRules.ifTrue(
                                MaterialRules.not(yBelow63), MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.SWAMP, 0.0), water)
                            )
                        )
                    ),
                    MaterialRules.ifTrue(
                        isBiome(biomes, Biomes.MANGROVE_SWAMP),
                        MaterialRules.ifTrue(
                            yBelow60,
                            MaterialRules.ifTrue(
                                MaterialRules.not(yBelow63), MaterialRules.ifTrue(MaterialRules.noiseCondition2d(Noises.SWAMP, 0.0), water)
                            )
                        )
                    )
                )
            ),
            MaterialRules.ifTrue(
                isBiome(biomes, Biomes.BADLANDS, Biomes.ERODED_BADLANDS, Biomes.WOODED_BADLANDS),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(
                        MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR),
                        MaterialRules.sequence(
                            MaterialRules.ifTrue(yBelow256, orangeTerracotta),
                            MaterialRules.ifTrue(
                                yStart74,
                                MaterialRules.sequence(
                                    MaterialRules.ifTrue(surfaceNoiseLow, terracotta),
                                    MaterialRules.ifTrue(surfaceNoiseMid, terracotta),
                                    MaterialRules.ifTrue(surfaceNoiseHigh, terracotta),
                                    MaterialRules.bandlands()
                                )
                            ),
                            MaterialRules.ifTrue(
                                waterM1, MaterialRules.sequence(MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, false, CaveSurface.CEILING), redSandstone), redSand)
                            ),
                            MaterialRules.ifTrue(MaterialRules.not(hole), orangeTerracotta),
                            MaterialRules.ifTrue(waterStartM6, whiteTerracotta),
                            gravelSurface
                        )
                    ),
                    MaterialRules.ifTrue(
                        yStart63,
                        MaterialRules.sequence(
                            MaterialRules.ifTrue(
                                yBelow63, MaterialRules.ifTrue(MaterialRules.not(yStart74), orangeTerracotta)
                            ),
                            MaterialRules.bandlands()
                        )
                    ),
                    MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, true, CaveSurface.FLOOR), MaterialRules.ifTrue(waterStartM6, whiteTerracotta))
                )
            ),
            MaterialRules.ifTrue(
                MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR),
                MaterialRules.ifTrue(
                    waterM1,
                    MaterialRules.sequence(
                        MaterialRules.ifTrue(frozenOcean, MaterialRules.ifTrue(hole, air)),
                        midSurface
                    )
                )
            ),
            MaterialRules.ifTrue(
                waterStartM6,
                MaterialRules.sequence(
                    MaterialRules.ifTrue(
                        MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR), MaterialRules.ifTrue(frozenOcean, MaterialRules.ifTrue(hole, water))
                    ),
                    MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, true, CaveSurface.FLOOR), highSurface),
                    MaterialRules.ifTrue(beachBiomes, MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, true, 6, CaveSurface.FLOOR), sandstone)),
                    MaterialRules.ifTrue(desert, MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, true, 30, CaveSurface.FLOOR), sandstone))
                )
            ),
            MaterialRules.ifTrue(
                MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR),
                MaterialRules.sequence(
                    MaterialRules.ifTrue(isBiome(biomes, Biomes.FROZEN_PEAKS, Biomes.JAGGED_PEAKS), stone),
                    MaterialRules.ifTrue(isBiome(biomes, Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN), sandSurface),
                    gravelSurface
                )
            )
        );
        ImmutableList.Builder<MaterialRule> builder = ImmutableList.builder();
        if (bedrockRoof) {
            builder.add(
                MaterialRules.ifTrue(MaterialRules.not(MaterialRules.verticalGradient("bedrock_roof", VerticalAnchor.belowTop(5), VerticalAnchor.top())), bedrock)
            );
        }
        if (bedrockFloor) {
            builder.add(MaterialRules.ifTrue(MaterialRules.verticalGradient("bedrock_floor", VerticalAnchor.bottom(), VerticalAnchor.aboveBottom(5)), bedrock));
        }
        builder.addAll(oreVeins(functions));
        MaterialRule aboveSurface = MaterialRules.ifTrue(MaterialRules.abovePreliminarySurface(), body);
        builder.add(aboveGround ? aboveSurface : body);
        builder.add(MaterialRules.sequence(
                MaterialRules.ifTrue(isBiome(biomes, Biomes.SULFUR_CAVES), sulfurCaveBands),
                MaterialRules.ifTrue(isBiome(biomes, Biomes.ICE_CAVES), iceCaveBands),
                MaterialRules.ifTrue(MaterialRules.verticalGradient("deepslate", VerticalAnchor.absolute(0), VerticalAnchor.absolute(8)), deepslate)
        ));
        // 26.4 moved the default-block fill out of NoiseGeneratorSettings and into the end of
        // the material rule (OverworldMaterialRules.createOverworldLike ends with STONE).
        // Without it, every solid position no branch claims stays air.
        if (includeDefaultStone) {
            builder.add(stone);
        }
        return MaterialRules.sequence(builder.build().toArray(MaterialRule[]::new));
    }

    /** 26.3 moved ore veins from the noise router's density functions into the material rules. */
    private static List<MaterialRule> oreVeins(HolderGetter<DensityFunction> functions) {
        if (functions == null) {
            return List.of();
        }
        DensityFunction richness = NoiseRouterData.getFunction(functions, NoiseRouterData.ORE_VEIN_RICHNESS);
        DensityFunction gap = NoiseRouterData.getFunction(functions, NoiseRouterData.ORE_VEIN_GAP);
        return List.of(
            OreVeinRule.VeinType.COPPER.create(NoiseRouterData.getFunction(functions, NoiseRouterData.ORE_VEIN_COPPER_DENSITY), richness, gap),
            OreVeinRule.VeinType.IRON.create(NoiseRouterData.getFunction(functions, NoiseRouterData.ORE_VEIN_IRON_DENSITY), richness, gap)
        );
    }
}
