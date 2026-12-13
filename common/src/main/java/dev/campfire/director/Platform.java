package dev.campfire.director;

import java.nio.file.Path;
import java.util.ServiceLoader;

/** The few things that differ between Fabric, NeoForge and Forge. Each loader ships one implementation. */
public interface Platform {
    Path configDir();

    Path gameDir();

    /** "fabric", "neoforge" or "forge". */
    String loader();

    static Platform get() { return Holder.INSTANCE; }

    final class Holder {
        static final Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader()).findFirst()
                .orElseThrow(() -> new IllegalStateException("campfire-director: no Platform implementation for this loader"));

        private Holder() { }
    }
}
