package com.ee2be.proxy;

import com.ee2be.auth.XboxAuthManager;
import com.ee2be.config.GuiConfig;
import com.ee2be.config.ProxyConfig;
import com.ee2be.config.Socks5Support;
import com.ee2be.nethernet.NetherNetListener;
import com.ee2be.nethernet.PlayFabTokenManager;
import io.github.sendablemetatype.netty.channel.nethernet.signaling.ProxiedXboxRpcSignaling;
import io.github.sendablemetatype.netty.channel.nethernet.signaling.SignalingState;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import org.cloudburstmc.protocol.bedrock.BedrockServerSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Coordinates the local desktop EE2BE proxy lifecycle using the shared EE2BE CLI core package.
 */
public final class ProxyManager {
    private static final Logger log = LoggerFactory.getLogger(ProxyManager.class);

    private final GuiConfig config;
    private final XboxAuthManager xboxAuth;
    private final TransferRedirectCache transferRedirects = new TransferRedirectCache();
    private final Set<ProxySession> activeSessions = ConcurrentHashMap.newKeySet();

    private volatile EventLoopGroup upstreamGroup;
    private volatile NetherNetListener listener;
    private volatile Runnable statusChangeCallback;
    private volatile SignalingState signalingState = SignalingState.CLOSED;

    public ProxyManager(GuiConfig config) {
        this.config = config;
        this.xboxAuth = new XboxAuthManager(GuiConfig.xboxCacheFile());
        refreshProxySettings();
    }

    public void refreshProxySettings() {
        Socks5Support.apply(config.socks5);
        PlayFabTokenManager.setProxySupplier(Socks5Support::toJavaProxy);
        xboxAuth.setProxyHandler(Socks5Support.toMinecraftAuthProxyHandler());
    }

    public void setStatusChangeCallback(Runnable callback) {
        this.statusChangeCallback = callback;
    }

    public GuiConfig getConfig() {
        return config;
    }

    public XboxAuthManager getXboxAuth() {
        return xboxAuth;
    }

    public SignalingState getSignalingState() {
        return signalingState;
    }

    public boolean isRunning() {
        NetherNetListener l = listener;
        return l != null && l.isRunning();
    }

    public String getConnectionId() {
        NetherNetListener l = listener;
        return l != null ? l.getFullConnectionId() : null;
    }

    public int getActiveSessionCount() {
        return activeSessions.size();
    }

    private ProxyConfig toCoreConfig() {
        Path nnDir = GuiConfig.nethernetDir();
        ProxyConfig.UpstreamConfig up = new ProxyConfig.UpstreamConfig(
                config.upstreamHost,
                config.upstreamPort,
                config.onlineMode,
                GuiConfig.xboxCacheFile(),
                "",
                config.upstreamProtocol
        );
        ProxyConfig.NetherNetConfig nn = new ProxyConfig.NetherNetConfig(
                "0.0.0.0",
                config.icePort,
                nnDir.resolve("identity.pem"),
                nnDir.resolve("connection-id.yml"),
                "WARNING",
                List.of(),
                List.of(),
                new ProxyConfig.HttpSignalingConfig(false, 19134)
        );
        ProxyConfig.GeneralConfig gen = new ProxyConfig.GeneralConfig(4, true, true, false);
        return new ProxyConfig(up, nn, gen);
    }

    public synchronized void start() throws Exception {
        if (isRunning()) {
            return;
        }
        refreshProxySettings();

        if (config.socks5.isActive()) {
            log.info("[Proxy] SOCKS5 enabled ({}:{}) for Auth / PlayFab / Signaling (Bedrock server stays direct)",
                    config.socks5.host, config.socks5.port);
        } else {
            log.info("[Proxy] SOCKS5 disabled (direct connection)");
        }

        this.upstreamGroup = new MultiThreadIoEventLoopGroup(
                Math.max(2, Runtime.getRuntime().availableProcessors()),
                NioIoHandler.newFactory()
        );
        this.listener = new NetherNetListener(
                toCoreConfig(),
                this::handleNewSession,
                state -> {
                    this.signalingState = state;
                    notifyStatusChanged();
                },
                ProxiedXboxRpcSignaling::create
        );
        this.listener.start();
        notifyStatusChanged();
    }

    public synchronized void stop() {
        for (ProxySession session : activeSessions) {
            session.close("Proxy stopped");
        }
        activeSessions.clear();

        if (listener != null) {
            listener.shutdown();
            listener = null;
        }
        if (upstreamGroup != null) {
            upstreamGroup.shutdownGracefully(100, 500, TimeUnit.MILLISECONDS).syncUninterruptibly();
            upstreamGroup = null;
        }
        signalingState = SignalingState.CLOSED;
        notifyStatusChanged();
    }

    private void handleNewSession(BedrockServerSession downstream) {
        ProxySession session = new ProxySession(
                toCoreConfig(),
                xboxAuth,
                upstreamGroup,
                transferRedirects,
                downstream,
                closed -> {
                    activeSessions.remove(closed);
                    notifyStatusChanged();
                }
        );
        activeSessions.add(session);
        session.init();
        notifyStatusChanged();
    }

    private void notifyStatusChanged() {
        Runnable cb = statusChangeCallback;
        if (cb != null) {
            try {
                cb.run();
            } catch (Exception ignored) {
            }
        }
    }
}
