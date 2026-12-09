package com.ee2be.nethernet;

import com.ee2be.config.GuiConfig;
import io.github.sendablemetatype.netty.channel.nethernet.NetherNetChannelFactory;
import io.github.sendablemetatype.netty.channel.nethernet.NetherNetChildChannel;
import io.github.sendablemetatype.netty.channel.nethernet.NetherNetServerChannel;
import io.github.sendablemetatype.netty.channel.nethernet.config.NetherChannelOption;
import io.github.sendablemetatype.netty.channel.nethernet.engine.NetherNetEngine;
import io.github.sendablemetatype.netty.channel.nethernet.engine.webrtc.WebRtcEngine;
import io.github.sendablemetatype.netty.channel.nethernet.signaling.NetherNetXboxRpcSignaling;
import io.github.sendablemetatype.netty.channel.nethernet.signaling.ProxiedXboxRpcSignaling;
import io.github.sendablemetatype.netty.channel.nethernet.signaling.SignalingHealth;
import io.github.sendablemetatype.netty.channel.nethernet.signaling.SignalingState;
import io.github.sendablemetatype.netty.util.nethernet.ServerIdentity;
import io.github.sendablemetatype.webrtc.logging.Logging.Severity;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.util.concurrent.GlobalEventExecutor;
import org.cloudburstmc.protocol.bedrock.BedrockPeer;
import org.cloudburstmc.protocol.bedrock.BedrockServerSession;
import org.cloudburstmc.protocol.bedrock.PacketDirection;
import org.cloudburstmc.protocol.bedrock.data.PacketCompressionAlgorithm;
import org.cloudburstmc.protocol.bedrock.netty.codec.compression.CompressionCodec;
import org.cloudburstmc.protocol.bedrock.netty.codec.packet.BedrockPacketCodec;
import org.cloudburstmc.protocol.bedrock.netty.codec.packet.BedrockPacketCodec_v3;
import org.cloudburstmc.protocol.bedrock.netty.initializer.BedrockChannelInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Hosts the local NetherNet (WebRTC) server endpoint and connects to Microsoft's
 * Xbox RPC signaling service (via SOCKS5 when enabled).
 */
public final class NetherNetListener {
    private static final Logger log = LoggerFactory.getLogger(NetherNetListener.class);
    private static final String IDENTITY_DOMAIN = "self";
    private static final Duration READY_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration TERMINATION_TIMEOUT = Duration.ofSeconds(10);

    private final GuiConfig config;
    private final Consumer<BedrockServerSession> sessionConsumer;
    private final Consumer<SignalingState> stateListener;
    private final ChannelGroup playerChannels = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);

    private ConnectionIdStore.Identity connectionIdentity;
    private PlayFabTokenManager tokenManager;
    private XboxSignalingTokens signalingTokens;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private NetherNetServerChannel endpointChannel;
    private NetherNetXboxRpcSignaling xboxSignaling;
    private volatile boolean running;

    public NetherNetListener(
            GuiConfig config,
            Consumer<BedrockServerSession> sessionConsumer,
            Consumer<SignalingState> stateListener
    ) {
        this.config = config;
        this.sessionConsumer = sessionConsumer;
        this.stateListener = stateListener;
    }

    public synchronized void start() throws Exception {
        if (running) {
            return;
        }

        Path nnDir = GuiConfig.nethernetDir();
        this.connectionIdentity = ConnectionIdStore.loadOrCreate(nnDir.resolve("connection-id.txt"));
        this.tokenManager = new PlayFabTokenManager(
                connectionIdentity.playfabCustomId(),
                connectionIdentity.playfabDeviceId()
        );

        Path identityFile = nnDir.resolve("identity.pem");
        Files.createDirectories(nnDir);
        ServerIdentity serverIdentity = ServerIdentity.loadOrCreate(identityFile, IDENTITY_DOMAIN);
        log.info("[NetherNet] Loaded server identity (SHA-256 {})", serverIdentity.fingerprint());

        InetSocketAddress iceBind = new InetSocketAddress("0.0.0.0", config.icePort);

        this.bossGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
        this.workerGroup = new MultiThreadIoEventLoopGroup(
                Math.max(2, Runtime.getRuntime().availableProcessors()),
                NioIoHandler.newFactory()
        );

        ServerBootstrap bootstrap = new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channelFactory(NetherNetChannelFactory.server(() -> createEngine(Severity.WARNING)))
                .option(NetherChannelOption.NETHER_SERVER_IDENTITY, serverIdentity)
                .option(NetherChannelOption.NETHER_SERVER_SHARED_ICE_PORT, true)
                .option(NetherChannelOption.NETHER_SERVER_MAX_SESSIONS, 4)
                .childHandler(new DownstreamChannelInitializer());

        ChannelFuture bindFuture = bootstrap.bind(iceBind);
        this.endpointChannel = (NetherNetServerChannel) bindFuture.channel();
        bindFuture.sync();

        this.endpointChannel.ready().toCompletableFuture()
                .get(READY_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        InetSocketAddress boundIce = (InetSocketAddress) endpointChannel.localAddress();
        log.info("[NetherNet] WebRTC ICE listening on UDP {}:{}", boundIce.getHostString(), boundIce.getPort());

        log.info("[NetherNet] Authenticating with PlayFab for Microsoft signaling...");
        String mcToken = tokenManager.authenticate();
        this.signalingTokens = new XboxSignalingTokens(tokenManager);
        this.xboxSignaling = ProxiedXboxRpcSignaling.create(connectionIdentity.connectionId(), signalingTokens);
        this.xboxSignaling.addHealthListener(this::onSignalingHealth);
        this.endpointChannel.addSource(xboxSignaling);

        this.running = true;

        String fullConnectionId = getFullConnectionId();
        if (mcToken != null && fullConnectionId != null) {
            log.info("[NetherNet] Connection ID ready: {}", fullConnectionId);
        } else {
            log.warn("[NetherNet] Could not acquire PlayFab MCToken immediately; retrying in background...");
        }
    }

    private void onSignalingHealth(SignalingHealth health) {
        SignalingState state = health.state();
        if (state == SignalingState.CONNECTED) {
            String fullId = getFullConnectionId();
            log.info("[NetherNet] Microsoft Xbox RPC signaling CONNECTED (ID: {})",
                    fullId != null ? fullId : connectionIdentity.connectionId());
        } else if (state == SignalingState.RECONNECTING) {
            Throwable cause = health.lastFailure();
            log.warn("[NetherNet] Signaling RECONNECTING (failures={}): {}",
                    health.failedAttempts(), cause != null ? cause.getMessage() : "connection lost");
        } else if (state == SignalingState.CLOSED) {
            log.info("[NetherNet] Signaling CLOSED");
        }
        if (stateListener != null) {
            stateListener.accept(state);
        }
    }

    public String getFullConnectionId() {
        if (connectionIdentity == null || tokenManager == null) {
            return null;
        }
        String pmid = tokenManager.getPmsgId();
        if (pmid == null || pmid.isBlank()) {
            return null;
        }
        return connectionIdentity.connectionId() + pmid.replace("-", "").toLowerCase(Locale.ROOT);
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isSignalingConnected() {
        NetherNetXboxRpcSignaling xbox = xboxSignaling;
        return xbox != null && xbox.health().state() == SignalingState.CONNECTED;
    }

    public int activePlayerCount() {
        return playerChannels.size();
    }

    public synchronized void shutdown() {
        running = false;
        try {
            playerChannels.close().awaitUninterruptibly(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
        if (endpointChannel != null) {
            try {
                endpointChannel.close().awaitUninterruptibly(2, TimeUnit.SECONDS);
                endpointChannel.termination().toCompletableFuture()
                        .get(TERMINATION_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            } catch (Exception ignored) {
            }
            endpointChannel = null;
        }
        xboxSignaling = null;
        if (signalingTokens != null) {
            signalingTokens.close();
            signalingTokens = null;
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully(100, 500, TimeUnit.MILLISECONDS).syncUninterruptibly();
            workerGroup = null;
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully(100, 500, TimeUnit.MILLISECONDS).syncUninterruptibly();
            bossGroup = null;
        }
    }

    private static NetherNetEngine createEngine(Severity severity) {
        return WebRtcEngine.builder()
                .nativeLogThreshold(severity)
                .build();
    }

    private final class DownstreamChannelInitializer extends BedrockChannelInitializer<BedrockServerSession> {
        @Override
        protected void preInitChannel(Channel channel) {
            playerChannels.add(channel);
            if (channel instanceof NetherNetChildChannel child) {
                log.info("[NetherNet] Incoming Education Edition WebRTC join (connectionId={})",
                        child.attr(NetherNetChildChannel.CONNECTION_ID).get());
            }
            channel.attr(PacketDirection.ATTRIBUTE).set(PacketDirection.CLIENT_BOUND);
            channel.pipeline()
                    .addLast(NetherNetBatchWrapperCodec.NAME, NetherNetBatchWrapperCodec.INSTANCE)
                    .addLast(CompressionCodec.NAME, new CompressionCodec(
                            getCompression(PacketCompressionAlgorithm.ZLIB, 11, true), false));
        }

        @Override
        protected void initPacketCodec(Channel channel) {
            channel.pipeline().addLast(BedrockPacketCodec.NAME, new BedrockPacketCodec_v3());
        }

        @Override
        protected BedrockPeer createPeer(Channel channel) {
            return new NetherNetProxyPeer(channel, this::createSession);
        }

        @Override
        public BedrockServerSession createSession0(BedrockPeer peer, int subClientId) {
            return new BedrockServerSession(peer, subClientId);
        }

        @Override
        protected void initSession(BedrockServerSession session) {
            sessionConsumer.accept(session);
        }
    }
}
