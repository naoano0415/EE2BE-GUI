package com.ee2be.gui.update;

import com.ee2be.config.GuiConfig;
import com.ee2be.config.Socks5Support;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.IntConsumer;

/**
 * Checks GitHub Releases for newer versions of EE2BE-GUI, downloads the release ZIP
 * (respecting SOCKS5 settings), and launches the standalone external updater script
 * so EE2BE.exe can replace itself cleanly without Administrator privileges.
 */
public final class UpdateService {
    public static final String REPO = "naoano0415/EE2BE-GUI";
    public static final String FALLBACK_VERSION = "1.1.0";
    private static final String LATEST_RELEASE_API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases";
    private static final String USER_AGENT = "EE2BE-GUI-Updater/1.0";

    public record ReleaseInfo(
            String tagName,
            String version,
            String htmlUrl,
            String notes,
            String assetName,
            String downloadUrl,
            long assetSize
    ) {}

    private UpdateService() {}

    public static String currentVersion() {
        String prop = System.getProperty("jpackage.app-version");
        if (prop != null && !prop.isBlank()) {
            return normalizeVersion(prop);
        }
        return FALLBACK_VERSION;
    }

    public static String releasesPageUrl() {
        return RELEASES_PAGE;
    }

    /**
     * Queries GitHub Releases API for the latest release and returns it if newer than {@link #currentVersion()}.
     * Returns {@code null} when already up-to-date.
     */
    public static ReleaseInfo checkForUpdate() throws IOException {
        ReleaseInfo latest = fetchLatestRelease();
        if (latest == null) {
            return null;
        }
        return isNewer(latest.version(), currentVersion()) ? latest : null;
    }

    public static ReleaseInfo fetchLatestRelease() throws IOException {
        String jsonStr = Socks5Support.httpGet(URI.create(LATEST_RELEASE_API), USER_AGENT, null, 10_000);
        JsonObject root = JsonParser.parseString(jsonStr).getAsJsonObject();

        String tag = getString(root, "tag_name");
        if (tag == null || tag.isBlank()) {
            return null;
        }
        String version = normalizeVersion(tag);
        String htmlUrl = getString(root, "html_url");
        if (htmlUrl == null || htmlUrl.isBlank()) {
            htmlUrl = RELEASES_PAGE;
        }
        String notes = getString(root, "body");
        if (notes == null) {
            notes = "";
        }

        String assetName = null;
        String downloadUrl = null;
        long assetSize = -1;
        if (root.has("assets") && root.get("assets").isJsonArray()) {
            JsonArray assets = root.getAsJsonArray("assets");
            for (JsonElement el : assets) {
                if (!el.isJsonObject()) continue;
                JsonObject a = el.getAsJsonObject();
                String name = getString(a, "name");
                if (name != null && name.toLowerCase().endsWith(".zip")) {
                    assetName = name;
                    downloadUrl = getString(a, "browser_download_url");
                    assetSize = a.has("size") ? a.get("size").getAsLong() : -1;
                    break;
                }
            }
        }
        return new ReleaseInfo(tag, version, htmlUrl, notes, assetName, downloadUrl, assetSize);
    }

    /**
     * Downloads the release ZIP to %LOCALAPPDATA%/EE2BE-GUI/updates/ with 0..100 progress updates.
     */
    public static Path downloadReleaseZip(ReleaseInfo release, IntConsumer onProgress) throws IOException {
        if (release.downloadUrl() == null || release.downloadUrl().isBlank()) {
            throw new IOException("リリースに ZIP ファイルが添付されていません");
        }

        Path updatesDir = GuiConfig.appDataDir().resolve("updates");
        Files.createDirectories(updatesDir);
        Path targetZip = updatesDir.resolve("update-" + release.version() + ".zip");

        HttpURLConnection conn = openFollowingRedirects(release.downloadUrl(), 5);
        long total = conn.getContentLengthLong();
        if (total <= 0) {
            total = release.assetSize();
        }

        try (InputStream in = conn.getInputStream();
             OutputStream out = Files.newOutputStream(targetZip)) {
            byte[] buf = new byte[32 * 1024];
            long downloaded = 0;
            int lastPct = -1;
            int read;
            while ((read = in.read(buf)) != -1) {
                out.write(buf, 0, read);
                downloaded += read;
                if (total > 0 && onProgress != null) {
                    int pct = (int) Math.min(100, (downloaded * 100L) / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        onProgress.accept(pct);
                    }
                }
            }
            if (onProgress != null) {
                onProgress.accept(100);
            }
        } finally {
            conn.disconnect();
        }
        return targetZip;
    }

    /**
     * Detects the installed portable EE2BE app directory (containing {@code EE2BE.exe}).
     * Returns {@code null} when running from a Gradle/IDE dev environment.
     */
    public static Path detectAppDir() {
        try {
            Path codeLoc = Path.of(UpdateService.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path dir = Files.isRegularFile(codeLoc) ? codeLoc.getParent() : codeLoc;
            // Inside jpackage app-image: <AppDir>/app/ee2be-gui.jar
            if (dir != null && dir.getParent() != null && Files.exists(dir.getParent().resolve("EE2BE.exe"))) {
                return dir.getParent();
            }
            if (dir != null && Files.exists(dir.resolve("EE2BE.exe"))) {
                return dir;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Extracts {@code updater.ps1} to a temp path outside the install directory and spawns
     * the external PowerShell updater process to wait for this PID, replace files, and relaunch.
     */
    public static void launchExternalUpdater(Path appDir, Path zipPath) throws IOException {
        Path updatesDir = GuiConfig.appDataDir().resolve("updates");
        Files.createDirectories(updatesDir);
        Path runnerScript = updatesDir.resolve("run-updater.ps1");

        // Prefer bundled updater/updater.ps1 if present, else fall back to embedded resource
        Path bundled = appDir.resolve("updater").resolve("updater.ps1");
        if (Files.exists(bundled)) {
            Files.copy(bundled, runnerScript, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } else {
            try (InputStream in = UpdateService.class.getResourceAsStream("/updater.ps1")) {
                if (in == null) {
                    throw new IOException("アップデータスクリプト (updater.ps1) が見つかりません");
                }
                Files.write(runnerScript, in.readAllBytes());
            }
        }

        long pid = ProcessHandle.current().pid();
        ProcessBuilder pb = new ProcessBuilder(
                "powershell.exe",
                "-NoProfile",
                "-ExecutionPolicy", "Bypass",
                "-WindowStyle", "Hidden",
                "-File", runnerScript.toAbsolutePath().toString(),
                "-AppPid", String.valueOf(pid),
                "-AppDir", appDir.toAbsolutePath().toString(),
                "-ZipPath", zipPath.toAbsolutePath().toString()
        );
        pb.directory(updatesDir.toFile());
        pb.start();
    }

    private static HttpURLConnection openFollowingRedirects(String url, int maxRedirects) throws IOException {
        String current = url;
        for (int i = 0; i <= maxRedirects; i++) {
            HttpURLConnection conn = (HttpURLConnection) URI.create(current).toURL().openConnection(Socks5Support.toJavaProxy());
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isBlank()) {
                    throw new IOException("Redirect without Location header");
                }
                current = loc;
                continue;
            }
            if (code < 200 || code >= 300) {
                conn.disconnect();
                throw new IOException("HTTP " + code + " while downloading update");
            }
            return conn;
        }
        throw new IOException("Too many redirects while downloading update");
    }

    public static String normalizeVersion(String raw) {
        if (raw == null) return "0.0.0";
        String s = raw.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1);
        }
        int dash = s.indexOf('-');
        if (dash > 0) {
            s = s.substring(0, dash);
        }
        return s;
    }

    public static boolean isNewer(String candidate, String current) {
        int[] a = parseSemver(candidate);
        int[] b = parseSemver(current);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return a[i] > b[i];
            }
        }
        return false;
    }

    private static int[] parseSemver(String v) {
        int[] out = new int[3];
        String[] parts = normalizeVersion(v).split("\\.");
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            try {
                out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private static String getString(JsonObject obj, String key) {
        return (obj.has(key) && obj.get(key).isJsonPrimitive()) ? obj.get(key).getAsString() : null;
    }
}
