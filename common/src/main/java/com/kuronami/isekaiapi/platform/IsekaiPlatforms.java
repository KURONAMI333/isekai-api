package com.kuronami.isekaiapi.platform;

import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import java.util.Objects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Process-wide holder for the installed {@link IsekaiPlatform}.
 *
 * <p>The loader entry point installs the real platform once
 * ({@link #set(IsekaiPlatform)}); tests install a stub with the same call and restore the
 * fallback with {@link #reset()}. Reads are a volatile field access, so the hot paths
 * ({@code currentServer()} on every structure-placement candidate) pay nothing measurable.
 *
 * <p>Before an install the fallback answers the "nothing is running" variant of every
 * question: no server, no mods, not a client. That is the same answer the old direct
 * {@code ServerLifecycleHooks} call gave in datagen and unit tests, so behaviour there is
 * unchanged. The one method that cannot degrade silently — sending a packet — throws, so a
 * wiring mistake fails at the first sync instead of dropping data invisibly.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class IsekaiPlatforms {

    private static final IsekaiPlatform FALLBACK = new IsekaiPlatform() {
        @Override
        public @Nullable MinecraftServer currentServer() {
            return null;
        }

        @Override
        public boolean isModLoaded(String modId) {
            return false;
        }

        @Override
        public boolean isClientDist() {
            return false;
        }

        @Override
        public void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload) {
            throw new IllegalStateException(
                    "no IsekaiPlatform installed: the loader entry point must call IsekaiPlatforms.set(...)");
        }
    };

    private static volatile IsekaiPlatform platform = FALLBACK;

    private IsekaiPlatforms() {}

    /** The installed platform; never {@code null}. */
    public static IsekaiPlatform get() {
        return platform;
    }

    /**
     * Install the platform. Called once from the loader entry point, or by a test that needs
     * a stub; a second call replaces the previous instance.
     */
    public static void set(IsekaiPlatform implementation) {
        platform = Objects.requireNonNull(implementation, "implementation");
    }

    /** Restore the fallback. Tests call this after {@link #set(IsekaiPlatform)}. */
    public static void reset() {
        platform = FALLBACK;
    }
}
