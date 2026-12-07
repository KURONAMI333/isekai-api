package com.kuronami.isekaiapi.platform;

import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The platform holder is the only thing the shared code asks for loader state, so its two
 * behaviours have to be pinned: the pre-install fallback answers "nothing is running" without
 * throwing (datagen and unit tests rely on that), and a packet send before an install fails
 * loudly instead of dropping data.
 */
class IsekaiPlatformsTest {

    @AfterEach
    void clean() {
        IsekaiPlatforms.reset();
    }

    @Test
    void fallbackReportsNoServerAndNoMods() {
        IsekaiPlatform platform = IsekaiPlatforms.get();

        assertNull(platform.currentServer());
        assertFalse(platform.isModLoaded("minecraft"));
        assertFalse(platform.isClientDist());
    }

    @Test
    void sendingBeforeInstallFailsInsteadOfSilentlyDropping() {
        IsekaiPlatform platform = IsekaiPlatforms.get();

        assertThrows(IllegalStateException.class,
                () -> platform.sendAtmosphereSync(null, null));
    }

    @Test
    void installedPlatformIsReadBackAndResetRestoresTheFallback() {
        RecordingPlatform fake = new RecordingPlatform();
        IsekaiPlatforms.set(fake);

        assertSame(fake, IsekaiPlatforms.get());
        assertTrue(IsekaiPlatforms.get().isModLoaded("friend_mod"));
        assertTrue(IsekaiPlatforms.get().isClientDist());

        IsekaiPlatforms.reset();
        assertFalse(IsekaiPlatforms.get().isModLoaded("friend_mod"));
    }

    @Test
    void sendIsDelegatedWithTheSameArguments() {
        RecordingPlatform fake = new RecordingPlatform();
        IsekaiPlatforms.set(fake);

        IsekaiPlatforms.get().sendAtmosphereSync(null, null);

        assertEquals(List.of("send"), fake.calls);
    }

    @Test
    void installingNullIsAProgrammingError() {
        assertThrows(NullPointerException.class, () -> IsekaiPlatforms.set(null));
    }

    private static final class RecordingPlatform implements IsekaiPlatform {

        private final List<String> calls = new ArrayList<>();

        @Override
        public MinecraftServer currentServer() {
            calls.add("server");
            return null;
        }

        @Override
        public boolean isModLoaded(String modId) {
            return "friend_mod".equals(modId);
        }

        @Override
        public boolean isClientDist() {
            return true;
        }

        @Override
        public void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload) {
            calls.add("send");
        }
    }
}
