package com.ee2be.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Persistent JSON configuration for the EE2BE Windows Desktop GUI app.
 * Stored in {@code %LOCALAPPDATA%\EE2BE-GUI} so no administrator privileges are ever required.
 */
public final class GuiConfig {
    private static final Logger log = LoggerFactory.getLogger(GuiConfig.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String upstreamHost = "geo.hivebedrock.network";
    public int upstreamPort = 19132;
    public boolean onlineMode = true;
    public int upstreamProtocol = 0; // 0 = auto
    public int icePort = 19133;
    public boolean darkMode = true;

    public Socks5Settings socks5 = new Socks5Settings();
    public List<ServerPreset> servers = defaultServers();

    public static final class Socks5Settings {
        public boolean enabled = false;
        public String host = "127.0.0.1";
        public int port = 1080;
        public String username = "";
        public String password = "";

        public boolean isActive() {
            return enabled && host != null && !host.isBlank() && port > 0 && port <= 65535;
        }

        public boolean hasAuth() {
            return username != null && !username.isBlank();
        }

        public Socks5Settings copy() {
            Socks5Settings c = new Socks5Settings();
            c.enabled = this.enabled;
            c.host = this.host != null ? this.host.trim() : "";
            c.port = this.port;
            c.username = this.username != null ? this.username : "";
            c.password = this.password != null ? this.password : "";
            return c;
        }
    }

    public static final class ServerPreset {
        public String name;
        public String host;
        public int port;
        public boolean onlineMode = true;
        public int protocolVersion = 0; // 0 = auto, 1001 = 26.30, 2168 = 26.40, 2225 = 26.63

        public ServerPreset() {}

        public ServerPreset(String name, String host, int port, boolean onlineMode) {
            this(name, host, port, onlineMode, 0);
        }

        public ServerPreset(String name, String host, int port, boolean onlineMode, int protocolVersion) {
            this.name = name;
            this.host = host;
            this.port = port;
            this.onlineMode = onlineMode;
            this.protocolVersion = protocolVersion;
        }
    }

    public static List<ServerPreset> defaultServers() {
        List<ServerPreset> list = new ArrayList<>();
        list.add(new ServerPreset("The Hive", "geo.hivebedrock.network", 19132, true));
        list.add(new ServerPreset("CubeCraft", "play.cubecraft.net", 19132, true));
        list.add(new ServerPreset("Galaxite", "play.galaxite.net", 19132, true));
        list.add(new ServerPreset("Lifeboat", "play.lbsg.net", 19132, true));
        return list;
    }

    /**
     * Resolves a user-writable base directory without requiring Administrator privileges.
     */
    public static Path appDataDir() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base;
        if (localAppData != null && !localAppData.isBlank()) {
            base = Path.of(localAppData, "EE2BE-GUI");
        } else {
            base = Path.of(System.getProperty("user.home", "."), ".ee2be-gui");
        }
        try {
            Files.createDirectories(base);
        } catch (IOException e) {
            log.warn("Failed to create app data directory {}: {}", base, e.getMessage());
        }
        return base;
    }

    public static Path configFile() {
        return appDataDir().resolve("config.json");
    }

    public static Path dataDir() {
        Path dir = appDataDir().resolve("data");
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {
        }
        return dir;
    }

    public static Path nethernetDir() {
        Path dir = dataDir().resolve("nethernet");
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {
        }
        return dir;
    }

    public static Path xboxCacheFile() {
        return dataDir().resolve("xbox-auth.json");
    }

    public static GuiConfig load() {
        Path file = configFile();
        if (Files.exists(file)) {
            try {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                GuiConfig cfg = GSON.fromJson(json, GuiConfig.class);
                if (cfg != null) {
                    if (cfg.socks5 == null) cfg.socks5 = new Socks5Settings();
                    if (cfg.servers == null || cfg.servers.isEmpty()) cfg.servers = defaultServers();
                    if (cfg.upstreamHost == null || cfg.upstreamHost.isBlank()) cfg.upstreamHost = "geo.hivebedrock.network";
                    if (cfg.upstreamPort <= 0 || cfg.upstreamPort > 65535) cfg.upstreamPort = 19132;
                    if (cfg.icePort <= 0 || cfg.icePort > 65535) cfg.icePort = 19133;
                    return cfg;
                }
            } catch (Exception e) {
                log.warn("Failed to load config from {}: {}", file, e.getMessage());
            }
        }
        GuiConfig fresh = new GuiConfig();
        fresh.save();
        return fresh;
    }

    public synchronized void save() {
        try {
            Path file = configFile();
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("Failed to save config: {}", e.getMessage());
        }
    }
}
