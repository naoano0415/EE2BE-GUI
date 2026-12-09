package com.ee2be.nethernet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Persists the NetherNet Connection ID and PlayFab anonymous identity as JSON.
 */
public final class ConnectionIdStore {
    private static final Logger log = LoggerFactory.getLogger(ConnectionIdStore.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public record Identity(
            String connectionId,
            String playfabCustomId,
            String playfabDeviceId
    ) {}

    private ConnectionIdStore() {}

    public static Identity loadOrCreate(Path file) throws IOException {
        if (Files.exists(file)) {
            try {
                String raw = Files.readString(file, StandardCharsets.UTF_8);
                Identity loaded = GSON.fromJson(raw, Identity.class);
                if (loaded != null && loaded.connectionId() != null && !loaded.connectionId().isBlank()
                        && loaded.playfabCustomId() != null && !loaded.playfabCustomId().isBlank()
                        && loaded.playfabDeviceId() != null && !loaded.playfabDeviceId().isBlank()) {
                    return loaded;
                }
            } catch (Exception e) {
                log.warn("[NetherNet] Could not parse {}, generating fresh identity: {}", file, e.getMessage());
            }
        }

        String connId = Long.toUnsignedString(ThreadLocalRandom.current().nextLong(100_000_000_000_000_000L, Long.MAX_VALUE));
        String customId = "EE2BE-" + UUID.randomUUID().toString().replace("-", "");
        String deviceId = UUID.randomUUID().toString();
        Identity fresh = new Identity(connId, customId, deviceId);

        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(file, GSON.toJson(fresh), StandardCharsets.UTF_8);
        return fresh;
    }
}
