package com.kuronami.isekaiapi.tree;

import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's neutral tree-shape primitives for the vanilla
 * {@code TRUNK_PLACER_TYPE} / {@code FOLIAGE_PLACER_TYPE} registries, so datapacks reference
 * them from a standard {@code minecraft:tree} configured_feature via {@code "type":
 * "isekai_api:<name>"}. Trees stay datapack-authorable and interoperable with vanilla; blocks
 * remain {@code BlockStateProvider} slots, so the primitives carry no baked species or biome.
 * The loader entry point registers the singleton instances behind these suppliers.
 *
 * <p>The placer = SHAPE only. Density (forest vs sparse) is a placement concern (count /
 * rarity / Isekai's spatial conditions), kept separate from shape.
 *
 * <p>Currently registered:
 * <ul>
 *   <li>{@code isekai_api:leaning} — a curving/leaning trunk (palm, wind-bent), see
 *       {@link LeaningTrunkPlacer}.</li>
 *   <li>{@code isekai_api:curved} — a trunk that bends while it climbs, see
 *       {@link CurvedTrunkPlacer}.</li>
 *   <li>{@code isekai_api:sphere} — an ellipsoid leaf crown with edge jitter, see
 *       {@link SphereFoliagePlacer}.</li>
 *   <li>{@code isekai_api:frond} — eight arched, drooping fronds around the tip, see
 *       {@link FrondFoliagePlacer}.</li>
 *   <li>{@code isekai_api:none} — no leaves at all, for bare trunks, see
 *       {@link NoneFoliagePlacer}.</li>
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiTreePlacers {

    private static final TrunkPlacerType<LeaningTrunkPlacer> LEANING_TYPE =
            new TrunkPlacerType<>(LeaningTrunkPlacer.CODEC.codec());
    private static final TrunkPlacerType<CurvedTrunkPlacer> CURVED_TYPE =
            new TrunkPlacerType<>(CurvedTrunkPlacer.CODEC.codec());
    private static final TrunkPlacerType<BranchingTrunkPlacer> BRANCHING_TYPE =
            new TrunkPlacerType<>(BranchingTrunkPlacer.CODEC.codec());
    private static final FoliagePlacerType<SphereFoliagePlacer> SPHERE_TYPE =
            new FoliagePlacerType<>(SphereFoliagePlacer.CODEC.codec());
    private static final FoliagePlacerType<FrondFoliagePlacer> FROND_TYPE =
            new FoliagePlacerType<>(FrondFoliagePlacer.CODEC.codec());
    private static final FoliagePlacerType<FanFoliagePlacer> FAN_TYPE =
            new FoliagePlacerType<>(FanFoliagePlacer.CODEC.codec());
    private static final FoliagePlacerType<ConeFoliagePlacer> CONE_TYPE =
            new FoliagePlacerType<>(ConeFoliagePlacer.CODEC.codec());
    private static final FoliagePlacerType<DiscFoliagePlacer> DISC_TYPE =
            new FoliagePlacerType<>(DiscFoliagePlacer.CODEC.codec());
    private static final FoliagePlacerType<WeepingFoliagePlacer> WEEPING_TYPE =
            new FoliagePlacerType<>(WeepingFoliagePlacer.CODEC.codec());
    private static final FoliagePlacerType<NoneFoliagePlacer> NONE_TYPE =
            new FoliagePlacerType<>(NoneFoliagePlacer.CODEC.codec());

    public static final Supplier<TrunkPlacerType<LeaningTrunkPlacer>> LEANING =
            () -> LEANING_TYPE;
    public static final Supplier<TrunkPlacerType<CurvedTrunkPlacer>> CURVED =
            () -> CURVED_TYPE;
    public static final Supplier<TrunkPlacerType<BranchingTrunkPlacer>> BRANCHING =
            () -> BRANCHING_TYPE;
    public static final Supplier<FoliagePlacerType<SphereFoliagePlacer>> SPHERE =
            () -> SPHERE_TYPE;
    public static final Supplier<FoliagePlacerType<FrondFoliagePlacer>> FROND =
            () -> FROND_TYPE;
    public static final Supplier<FoliagePlacerType<FanFoliagePlacer>> FAN =
            () -> FAN_TYPE;
    public static final Supplier<FoliagePlacerType<ConeFoliagePlacer>> CONE =
            () -> CONE_TYPE;
    public static final Supplier<FoliagePlacerType<DiscFoliagePlacer>> DISC =
            () -> DISC_TYPE;
    public static final Supplier<FoliagePlacerType<WeepingFoliagePlacer>> WEEPING =
            () -> WEEPING_TYPE;
    public static final Supplier<FoliagePlacerType<NoneFoliagePlacer>> NONE =
            () -> NONE_TYPE;

    private IsekaiTreePlacers() {}
}
