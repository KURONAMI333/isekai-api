package com.kuronami.isekaiapi.biomemodifier;

import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.kuronami.isekaiapi.biomemodifier.phase.AddPhase;
import com.kuronami.isekaiapi.biomemodifier.phase.ModifyPhase;
import com.kuronami.isekaiapi.biomemodifier.phase.RemovePhase;
import com.kuronami.isekaiapi.platform.BiomeEditSink;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Applies one {@link WorldshapeDescriptor} to one biome through a {@link BiomeEditSink}.
 *
 * <p>This is the whole "what a worldshape does to a biome" sequence, with no loader in it. The
 * loader entry points ({@code ApplyWorldshapeBiomeModifier},
 * {@code ApplyWorldshapeRefBiomeModifier}) only match the biome, open a sink over their
 * builder, and pick the phase; a Fabric cell will call the same three methods from its
 * server-start pass, in the same order.
 *
 * <p><b>Phase order is the contract.</b> NeoForge walks {@code ADD} then {@code REMOVE} then
 * {@code MODIFY} ({@code BiomeModifier.Phase}), and the phases were written against that
 * order: the ADD takeover set is recorded before REMOVE decides whether the biome-wide carver
 * edit is still needed, and MODIFY carries no generation edit at all. A caller outside a
 * loader must therefore call {@link #applyAdd}, {@link #applyRemove},
 * {@link #applyModify} in that order for each matched biome. Calling them in another order
 * does not crash, but it changes which feature copies and carver edits a descriptor produces.
 *
 * <p>The biome key is passed separately from the holder because a programmatic caller can
 * hold a key-less {@code Holder.direct}; every dimension-scoped record needs a registry key
 * and the phases degrade to "record nothing" when it is absent.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class WorldshapeApplier {

    private WorldshapeApplier() {}

    /**
     * ADD phase: record this pass's feature takeover set, inject guarded copies of
     * {@code additions.features} and {@code feature_predicates}, append
     * {@code additions.carvers}, and re-inject the remapped ore/feature copies.
     */
    public static void applyAdd(WorldshapeDescriptor descriptor,
                                @Nullable ResourceKey<Biome> biomeKey,
                                BiomeEditSink sink) {
        AddPhase.registerFeatureScope(descriptor, biomeKey);
        AddPhase.additionalFeatures(descriptor, sink);
        AddPhase.additionalCarvers(descriptor, biomeKey, sink);
        AddPhase.remappedOreFeatures(descriptor, biomeKey, sink);
        AddPhase.predicatedFeatures(descriptor, biomeKey, sink);
    }

    /**
     * REMOVE phase: record {@code exclusions.carvers} for the carve pass, or drop them from
     * the builder when the generator the carve hook needs is not reachable.
     */
    public static void applyRemove(WorldshapeDescriptor descriptor,
                                   @Nullable ResourceKey<Biome> biomeKey,
                                   BiomeEditSink sink) {
        RemovePhase.excludedCarvers(descriptor, biomeKey, sink);
    }

    /**
     * MODIFY phase: record the per-(dimension, biome) mob spawn rule and apply the
     * atmosphere/climate overrides.
     */
    public static void applyModify(WorldshapeDescriptor descriptor,
                                   Holder<Biome> biome,
                                   BiomeEditSink sink) {
        ModifyPhase.mobSpawnStrategy(descriptor, biome);
        ModifyPhase.atmosphereOverride(descriptor, sink);
    }
}
