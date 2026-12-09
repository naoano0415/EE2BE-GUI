package com.ee2be.proxy;

import com.ee2be.auth.XboxAuthManager;
import com.ee2be.config.GuiConfig;
import com.ee2be.config.Socks5Support;
import com.ee2be.nethernet.NetherNetListener;
import io.github.sendablemetatype.netty.channel.nethernet.signaling.SignalingState;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import org.cloudburstmc.protocol.bedrock.BedrockServerSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Coordinates the local desktop EE2BE proxy lifecycle (NetherNet listener,
 * Xbox Auth, SOCKS5 routing, and active Education Edition sessions).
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
        Socks5Support.apply(config.socks5);
        this.xboxAuth = new XboxAuthManager(GuiConfig.xboxCacheFile());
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

    public synchronized void start() throws Exception {
        if (isRunning()) {
            return;
        }
        Socks5Support.apply(config.socks5);
        xboxAuth.refreshProxySettings();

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
        this.listener = new NetherNetListener(config, this::handleNewSession, state -> {
            this.signalingState = state;
            notifyStatusChanged();
        });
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
                config,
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
