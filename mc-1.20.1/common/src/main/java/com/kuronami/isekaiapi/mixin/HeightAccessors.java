package com.kuronami.isekaiapi.mixin;

import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.heightproviders.BiasedToBottomHeight;
import net.minecraft.world.level.levelgen.heightproviders.ConstantHeight;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.heightproviders.TrapezoidHeight;
import net.minecraft.world.level.levelgen.heightproviders.UniformHeight;
import net.minecraft.world.level.levelgen.heightproviders.VeryBiasedToBottomHeight;
import net.minecraft.world.level.levelgen.heightproviders.WeightedListHeight;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.util.random.SimpleWeightedRandomList;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Read accessors for the vanilla height-provider fields. In 1.20.1 these types are plain
 * classes with private fields (they became records later), so the extraction code reads them
 * through here instead of field access.
 */
@ApiStatus.Internal
public final class HeightAccessors {

    private HeightAccessors() {}

@ApiStatus.Internal
@Mixin(HeightRangePlacement.class)
public interface HeightRangePlacementAccessor {
    @Accessor("height")
    HeightProvider isekai$height();
}

@ApiStatus.Internal
@Mixin(UniformHeight.class)
public interface UniformHeightAccessor {
    @Accessor("minInclusive")
    VerticalAnchor isekai$minInclusive();

    @Accessor("maxInclusive")
    VerticalAnchor isekai$maxInclusive();
}

@ApiStatus.Internal
@Mixin(TrapezoidHeight.class)
public interface TrapezoidHeightAccessor {
    @Accessor("minInclusive")
    VerticalAnchor isekai$minInclusive();

    @Accessor("maxInclusive")
    VerticalAnchor isekai$maxInclusive();
}

@ApiStatus.Internal
@Mixin(ConstantHeight.class)
public interface ConstantHeightAccessor {
    @Accessor("value")
    VerticalAnchor isekai$value();
}

@ApiStatus.Internal
@Mixin(BiasedToBottomHeight.class)
public interface BiasedToBottomHeightAccessor {
    @Accessor("minInclusive")
    VerticalAnchor isekai$minInclusive();

    @Accessor("maxInclusive")
    VerticalAnchor isekai$maxInclusive();

    @Accessor("inner")
    int isekai$inner();
}

@ApiStatus.Internal
@Mixin(VeryBiasedToBottomHeight.class)
public interface VeryBiasedToBottomHeightAccessor {
    @Accessor("minInclusive")
    VerticalAnchor isekai$minInclusive();

    @Accessor("maxInclusive")
    VerticalAnchor isekai$maxInclusive();

    @Accessor("inner")
    int isekai$inner();
}

@ApiStatus.Internal
@Mixin(WeightedListHeight.class)
public interface WeightedListHeightAccessor {
    @Accessor("distribution")
    SimpleWeightedRandomList<HeightProvider> isekai$distribution();
}
}
