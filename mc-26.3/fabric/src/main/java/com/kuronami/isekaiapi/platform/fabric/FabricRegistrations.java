package com.kuronami.isekaiapi.platform.fabric;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.registry.IsekaiRegistries;
import com.kuronami.isekaiapi.registry.IsekaiRegistrationTable;
import com.kuronami.isekaiapi.registry.IsekaiSpiTypes;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Fabric registration bridge: walks {@link IsekaiRegistrationTable} once. The
 * five SPI registries are created as Fabric simple registries and handed to
 * {@link IsekaiSpiTypes}; every vanilla-extension entry registers straight into
 * its built-in registry. Ids and order are exactly the table's, so a datapack
 * written for the NeoForge cell decodes identically here.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class FabricRegistrations implements IsekaiRegistrationTable.Registrar {

    private static final Set<ResourceKey<?>> SPI_KEYS = Set.of(
            IsekaiRegistries.SPATIAL_PREDICATE_TYPE,
            IsekaiRegistries.REMAP_STRATEGY_TYPE,
            IsekaiRegistries.BIOME_ZONE_TYPE,
            IsekaiRegistries.SURFACE_ANCHOR_TYPE,
            IsekaiRegistries.TRANSITION_RULE_TYPE);

    private final Map<ResourceKey<? extends Registry<?>>, Registry<?>> spiRegistries = new HashMap<>();

    private FabricRegistrations() {}

    public static void registerAll() {
        var registrar = new FabricRegistrations();
        IsekaiRegistrationTable.registerAll(registrar);
        registrar.installSpi();
        IsekaiApi.LOGGER.info("[Isekai] Fabric registries populated (5 SPI + worldgen types)");
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> void register(ResourceKey<? extends Registry<?>> registry, String id, Supplier<T> value) {
        Identifier location = Identifier.fromNamespaceAndPath(IsekaiApi.MODID, id);
        if (SPI_KEYS.contains(registry)) {
            var reg = (Registry<T>) spiRegistries.computeIfAbsent(registry,
                    ignored -> FabricRegistryBuilder.create((ResourceKey) registry).buildAndRegister());
            Registry.register(reg, location, value.get());
        } else {
            // 26.3: the table keys these by their datapack registries
            // (worldgen/material_rule, worldgen/feature), but the codec types
            // live in the *_type built-in registries.
            ResourceKey<?> lookup = registry;
            if (registry.equals(Registries.MATERIAL_RULE)) {
                lookup = Registries.MATERIAL_RULE_TYPE;
            } else if (registry.equals(Registries.FEATURE)) {
                lookup = Registries.FEATURE_TYPE;
            }
            var found = BuiltInRegistries.REGISTRY.getOptional((ResourceKey) lookup);
            if (found.isEmpty()) {
                throw new IllegalStateException("no built-in registry for " + registry.identifier());
            }
            Registry<T> reg = (Registry<T>) found.get();
            Registry.register(reg, location, value.get());
        }
    }

    private void installSpi() {
        IsekaiSpiTypes.installSpatialPredicateRegistry(() -> spi(IsekaiRegistries.SPATIAL_PREDICATE_TYPE));
        IsekaiSpiTypes.installRemapStrategyRegistry(() -> spi(IsekaiRegistries.REMAP_STRATEGY_TYPE));
        IsekaiSpiTypes.installBiomeZoneRegistry(() -> spi(IsekaiRegistries.BIOME_ZONE_TYPE));
        IsekaiSpiTypes.installSurfaceAnchorRegistry(() -> spi(IsekaiRegistries.SURFACE_ANCHOR_TYPE));
        IsekaiSpiTypes.installTransitionRuleRegistry(() -> spi(IsekaiRegistries.TRANSITION_RULE_TYPE));
    }

    @SuppressWarnings("unchecked")
    private <T> Registry<T> spi(ResourceKey<? extends Registry<T>> key) {
        return (Registry<T>) spiRegistries.get(key);
    }
}
