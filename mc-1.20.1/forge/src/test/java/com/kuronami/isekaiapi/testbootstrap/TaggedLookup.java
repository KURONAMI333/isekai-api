package com.kuronami.isekaiapi.testbootstrap;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link VanillaRegistries#createLookup()} with the two vanilla biome tags the codec
 * tests reference bound. On 1.20.1, {@code createLookup()} builds fresh datapack
 * registries whose tag maps are empty, and DFU 6's HolderSet tag codec throws
 * "Missing tag" (instead of returning an error) for unbound tags; 1.21.x loads the
 * vanilla tags. Binding them here reproduces the 1.21.x test environment.
 */
public final class TaggedLookup {

    private TaggedLookup() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static HolderLookup.Provider create() {
        HolderLookup.Provider base = VanillaRegistries.createLookup();
        // RegistrySetBuilder's lookup does not expose its registry and carries no tags;
        // substitute a MappedRegistry copy of the biome registry with tags bound.
        net.minecraft.core.MappedRegistry<Biome> biomeRegistry =
                new net.minecraft.core.MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.experimental());
        base.lookupOrThrow(Registries.BIOME).listElements().forEach(ref ->
                biomeRegistry.register(ref.key(), ref.value(), com.mojang.serialization.Lifecycle.stable()));
        try {
            Map<TagKey<Biome>, List<Holder<Biome>>> bindings = new HashMap<>();
            bindings.put(TagKey.create(Registries.BIOME, new ResourceLocation("minecraft:is_forest")),
                    collectHolders(biomeRegistry, "minecraft:is_forest", new HashSet<>()));
            bindings.put(TagKey.create(Registries.BIOME, new ResourceLocation("minecraft:is_overworld")),
                    collectHolders(biomeRegistry, "minecraft:is_overworld", new HashSet<>()));
            biomeRegistry.bindTags(bindings);
        } catch (Exception e) {
            throw new IllegalStateException("failed to bind vanilla biome tags", e);
        }
        HolderLookup.RegistryLookup<Biome> biomeLookup = new HolderLookup.RegistryLookup<Biome>() {
            @Override
            public ResourceKey<? extends Registry<? extends Biome>> key() {
                return Registries.BIOME;
            }

            @Override
            public com.mojang.serialization.Lifecycle registryLifecycle() {
                return com.mojang.serialization.Lifecycle.experimental();
            }

            @Override
            public java.util.Optional<Holder.Reference<Biome>> get(ResourceKey<Biome> key) {
                return biomeRegistry.getHolder(key);
            }

            @Override
            public java.util.Optional<HolderSet.Named<Biome>> get(TagKey<Biome> key) {
                return biomeRegistry.getTag(key);
            }

            @Override
            public java.util.stream.Stream<HolderSet.Named<Biome>> listTags() {
                return biomeRegistry.getTags().map(com.mojang.datafixers.util.Pair::getSecond);
            }

            @Override
            public java.util.stream.Stream<Holder.Reference<Biome>> listElements() {
                return biomeRegistry.keySet().stream()
                        .map(loc -> biomeRegistry.getHolder(ResourceKey.create(Registries.BIOME, loc))
                                .orElseThrow());
            }
        };
        return new HolderLookup.Provider() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> java.util.Optional<HolderLookup.RegistryLookup<T>> lookup(
                    ResourceKey<? extends Registry<? extends T>> key) {
                if (key.equals(Registries.BIOME)) {
                    return java.util.Optional.of((HolderLookup.RegistryLookup<T>) biomeLookup);
                }
                return base.lookup(key);
            }
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<Holder<Biome>> collectHolders(Registry biome, String id, Set<String> visiting)
            throws Exception {
        if (!visiting.add(id)) {
            return List.of();
        }
        String path = id.substring(id.indexOf(':') + 1);
        String json;
        try (InputStream in = TaggedLookup.class
                .getResourceAsStream("/data/minecraft/tags/worldgen/biome/" + path + ".json")) {
            if (in == null) {
                throw new IllegalStateException("tag resource not found: " + path);
            }
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        List<Holder<Biome>> holders = new ArrayList<>();
        for (JsonElement el : root.getAsJsonArray("values")) {
            String value = el.isJsonObject() ? el.getAsJsonObject().get("id").getAsString() : el.getAsString();
            if (value.startsWith("#")) {
                holders.addAll(collectHolders(biome, value.substring(1), visiting));
            } else {
                ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, new ResourceLocation(value));
                biome.getHolder(key).ifPresent(h -> holders.add((Holder<Biome>) h));
            }
        }
        visiting.remove(id);
        return holders;
    }

}
