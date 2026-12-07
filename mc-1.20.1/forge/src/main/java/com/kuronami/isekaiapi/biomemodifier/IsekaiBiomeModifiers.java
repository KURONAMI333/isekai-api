package com.kuronami.isekaiapi.biomemodifier;

import com.kuronami.isekaiapi.IsekaiApi;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.ApiStatus;

/**
 * Registers Isekai's {@link BiomeModifier} serializers. Datapack consumers reference these
 * via {@code "type": "isekai_api:<name>"} inside
 * {@code data/<ns>/forge/biome_modifier/*.json}.
 *
 * <p>Currently registered:
 * <ul>
 *   <li>{@code isekai_api:apply_worldshape} — applies an entire
 *       {@link com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor} as a single modifier
 *       entry. Handles REMOVE / ADD / MODIFY phases (features, carvers, mob spawns,
 *       atmosphere). See {@link ApplyWorldshapeBiomeModifier} for behavior.</li>
 * </ul>
 *
 * <p>Structure-side serializers live in {@link com.kuronami.isekaiapi.structuremodifier.IsekaiStructureModifiers}.
 */
@ApiStatus.Internal
public final class IsekaiBiomeModifiers {

    public static final DeferredRegister<Codec<? extends BiomeModifier>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, IsekaiApi.MODID);

    public static final RegistryObject<Codec<ApplyWorldshapeBiomeModifier>> APPLY_WORLDSHAPE =
            SERIALIZERS.register("apply_worldshape", () -> ApplyWorldshapeBiomeModifier.MAP_CODEC.codec());

    public static final RegistryObject<Codec<ApplyWorldshapeRefBiomeModifier>> APPLY_WORLDSHAPE_REF =
            SERIALIZERS.register("apply_worldshape_ref", () -> ApplyWorldshapeRefBiomeModifier.MAP_CODEC.codec());

    private IsekaiBiomeModifiers() {}

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
        IsekaiApi.LOGGER.info("[Isekai] biome modifier serializers registered: apply_worldshape, apply_worldshape_ref");
    }
}
