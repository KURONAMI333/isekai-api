package com.kuronami.isekaiapi.injection;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.kuronami.isekaiapi.api.injection.LoadPredicate;
import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import com.kuronami.isekaiapi.platform.IsekaiPlatform;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.mojang.serialization.JsonOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link LoadPredicate} codec round-trips and evaluation: always, mod_loaded
 * (against a stub platform), and the not/and/or combinators.
 */
class LoadPredicateTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    @AfterEach
    void clean() {
        IsekaiPlatforms.reset();
    }

    private static LoadPredicate decode(String json) {
        JsonElement el = JsonParser.parseString(json);
        return LoadPredicate.CODEC.parse(JsonOps.INSTANCE, el)
                .getOrThrow(true, msg -> { throw new AssertionError("decode failed: " + msg + " for " + json); });
    }

    private static String encode(LoadPredicate predicate) {
        return LoadPredicate.CODEC.encodeStart(JsonOps.INSTANCE, predicate)
                .getOrThrow(true, msg -> { throw new AssertionError("encode failed: " + msg); }).toString();
    }

    private static void installPlatform(Set<String> loadedMods) {
        IsekaiPlatforms.set(new IsekaiPlatform() {
            @Override
            public @Nullable MinecraftServer currentServer() {
                return null;
            }

            @Override
            public boolean isModLoaded(String modId) {
                return loadedMods.contains(modId);
            }

            @Override
            public boolean isClientDist() {
                return false;
            }

            @Override
            public void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload) {
            }
        });
    }

    @Test
    void everyVariantDecodesFromItsCanonicalType() {
        assertInstanceOf(LoadPredicate.Always.class, decode("{\"type\":\"isekai_api:always\"}"));
        assertEquals(new LoadPredicate.ModLoaded("friend_mod"),
                decode("{\"type\":\"isekai_api:mod_loaded\",\"mod_id\":\"friend_mod\"}"));
        assertEquals(new LoadPredicate.Not(new LoadPredicate.Always()),
                decode("{\"type\":\"isekai_api:not\",\"predicate\":{\"type\":\"isekai_api:always\"}}"));
        assertEquals(new LoadPredicate.And(List.of(new LoadPredicate.Always())),
                decode("{\"type\":\"isekai_api:and\",\"predicates\":[{\"type\":\"isekai_api:always\"}]}"));
        assertEquals(new LoadPredicate.Or(List.of(new LoadPredicate.Always())),
                decode("{\"type\":\"isekai_api:or\",\"predicates\":[{\"type\":\"isekai_api:always\"}]}"));
    }

    @Test
    void roundTripThroughEncodeIsStable() {
        List<LoadPredicate> all = List.of(
                new LoadPredicate.Always(),
                new LoadPredicate.ModLoaded("friend_mod"),
                new LoadPredicate.Not(new LoadPredicate.ModLoaded("friend_mod")),
                new LoadPredicate.And(List.of(
                        new LoadPredicate.Always(), new LoadPredicate.ModLoaded("x"))),
                new LoadPredicate.Or(List.of(
                        new LoadPredicate.Not(new LoadPredicate.Always()))));
        for (LoadPredicate predicate : all) {
            assertEquals(predicate, decode(encode(predicate)), encode(predicate));
        }
    }

    @Test
    void evaluationFollowsTheCombinators() {
        installPlatform(Set.of("friend_mod"));
        assertTrue(new LoadPredicate.Always().test());
        assertTrue(new LoadPredicate.ModLoaded("friend_mod").test());
        assertFalse(new LoadPredicate.ModLoaded("absent_mod").test());
        assertFalse(new LoadPredicate.Not(new LoadPredicate.Always()).test());
        assertTrue(new LoadPredicate.Not(new LoadPredicate.ModLoaded("absent_mod")).test());
        assertTrue(new LoadPredicate.And(List.of(
                new LoadPredicate.Always(), new LoadPredicate.ModLoaded("friend_mod"))).test());
        assertFalse(new LoadPredicate.And(List.of(
                new LoadPredicate.Always(), new LoadPredicate.ModLoaded("absent_mod"))).test());
        assertTrue(new LoadPredicate.Or(List.of(
                new LoadPredicate.ModLoaded("absent_mod"), new LoadPredicate.Always())).test());
        assertFalse(new LoadPredicate.Or(List.of(
                new LoadPredicate.ModLoaded("absent_mod"))).test());
        // Empty combinators: and is vacuously true, or is false.
        assertTrue(new LoadPredicate.And(List.of()).test());
        assertFalse(new LoadPredicate.Or(List.of()).test());
    }

    @Test
    void withoutAnInstalledPlatformModLoadedIsFalse() {
        // The fallback platform answers "no mods loaded" (datagen/unit-test behaviour).
        assertFalse(new LoadPredicate.ModLoaded("minecraft").test());
        assertTrue(new LoadPredicate.Always().test());
    }

    @Test
    void unknownTypeAndBlankModIdAreRejected() {
        assertThrows(RuntimeException.class,
                () -> decode("{\"type\":\"isekai_api:sometimes\"}"));
        assertThrows(Exception.class,
                () -> decode("{\"type\":\"isekai_api:mod_loaded\",\"mod_id\":\"  \"}"));
    }
}
