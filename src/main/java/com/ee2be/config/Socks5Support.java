package com.ee2be.config;

import io.netty.handler.proxy.Socks5ProxyHandler;
import net.lenni0451.commons.httpclient.proxy.ProxyHandler;
import net.lenni0451.commons.httpclient.proxy.ProxyType;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * Central SOCKS5 routing helper.
 * Routes all non-Bedrock-server traffic (Xbox Auth, PlayFab, Minecraft Discovery,
 * Signaling-AFD, Xbox RPC WebSocket) through SOCKS5 when enabled, while leaving
 * actual Bedrock RakNet UDP server connections direct.
 */
public final class Socks5Support {
    private static volatile GuiConfig.Socks5Settings activeSettings = new GuiConfig.Socks5Settings();

    static {
        Authenticator.setDefault(new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                GuiConfig.Socks5Settings s = activeSettings;
                if (s != null && s.isActive() && s.hasAuth()) {
                    return new PasswordAuthentication(s.username, s.password != null ? s.password.toCharArray() : new char[0]);
                }
                return null;
            }
        });
    }

    private Socks5Support() {}

    public static void apply(GuiConfig.Socks5Settings settings) {
        activeSettings = settings != null ? settings.copy() : new GuiConfig.Socks5Settings();
    }

    public static GuiConfig.Socks5Settings current() {
        return activeSettings;
    }

    public static Proxy toJavaProxy() {
        return toJavaProxy(activeSettings);
    }

    public static Proxy toJavaProxy(GuiConfig.Socks5Settings s) {
        if (s == null || !s.isActive()) {
            return Proxy.NO_PROXY;
        }
        return new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(s.host, s.port));
    }

    public static ProxyHandler toMinecraftAuthProxyHandler() {
        GuiConfig.Socks5Settings s = activeSettings;
        if (s == null || !s.isActive()) {
            return new ProxyHandler();
        }
        if (s.hasAuth()) {
            return new ProxyHandler(ProxyType.SOCKS5, s.host, s.port, s.username, s.password);
        }
        return new ProxyHandler(ProxyType.SOCKS5, s.host, s.port);
    }

    public static Socks5ProxyHandler toNettyHandler() {
        GuiConfig.Socks5Settings s = activeSettings;
        if (s == null || !s.isActive()) {
            return null;
        }
        InetSocketAddress addr = new InetSocketAddress(s.host, s.port);
        if (s.hasAuth()) {
            return new Socks5ProxyHandler(addr, s.username, s.password);
        }
        return new Socks5ProxyHandler(addr);
    }

    /**
     * Executes an HTTPS GET request through the active SOCKS5 proxy (or direct if disabled).
     */
    public static String httpGet(URI uri, String userAgent, String authorization, int timeoutMs) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection(toJavaProxy());
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        if (userAgent != null) {
            conn.setRequestProperty("User-Agent", userAgent);
        }
        if (authorization != null) {
            conn.setRequestProperty("Authorization", authorization);
        }
        int status = conn.getResponseCode();
        InputStream stream = (status >= 200 && status < 300) ? conn.getInputStream() : conn.getErrorStream();
        String body = stream != null ? new String(stream.readAllBytes(), StandardCharsets.UTF_8) : "";
        conn.disconnect();
        if (status < 200 || status >= 300) {
            throw new HttpStatusException(status, body);
        }
        return body;
    }

    /**
     * Executes an HTTPS POST (JSON) request through the active SOCKS5 proxy (or direct if disabled).
     */
    public static String httpPostJson(URI uri, String userAgent, String jsonBody, int timeoutMs) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection(toJavaProxy());
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("Content-Type", "application/json");
        if (userAgent != null) {
            conn.setRequestProperty("User-Agent", userAgent);
        }
        byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(bytes);
        }
        int status = conn.getResponseCode();
        InputStream stream = (status >= 200 && status < 300) ? conn.getInputStream() : conn.getErrorStream();
        String body = stream != null ? new String(stream.readAllBytes(), StandardCharsets.UTF_8) : "";
        conn.disconnect();
        if (status < 200 || status >= 300) {
            throw new HttpStatusException(status, body);
        }
        return body;
    }

    /**
     * Tests connectivity through a candidate SOCKS5 configuration against Microsoft's discovery endpoint.
     */
    public static long testConnection(GuiConfig.Socks5Settings candidate) throws IOException {
        GuiConfig.Socks5Settings prev = activeSettings;
        try {
            activeSettings = candidate.copy();
            long start = System.currentTimeMillis();
            URI testUri = URI.create("https://client.discovery.minecraft-services.net/api/v1.0/discovery/MinecraftPE/builds/1.26.66");
            httpGet(testUri, "libhttpclient/1.0.0.0", null, 8000);
            return System.currentTimeMillis() - start;
        } finally {
            activeSettings = prev;
        }
    }

    public static final class HttpStatusException extends IOException {
        private final int status;
        private final String body;

        public HttpStatusException(int status, String body) {
            super("HTTP " + status + ": " + body);
            this.status = status;
            this.body = body;
        }

        public int status() {
            return status;
        }

        public String body() {
            return body;
        }
    }
}
