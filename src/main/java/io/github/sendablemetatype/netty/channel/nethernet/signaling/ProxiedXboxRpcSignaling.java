package io.github.sendablemetatype.netty.channel.nethernet.signaling;

import com.ee2be.config.Socks5Support;
import io.github.sendablemetatype.netty.channel.nethernet.NetherNetConstants;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketClientProtocolHandler;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;
import io.netty.handler.proxy.Socks5ProxyHandler;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLException;
import javax.net.ssl.TrustManagerFactory;
import java.net.SocketAddress;
import java.net.URI;
import java.util.UUID;

/**
 * Extension of {@link NetherNetXboxRpcSignaling} that routes the Xbox RPC signaling
 * WebSocket through {@link Socks5Support} when SOCKS5 is enabled, without affecting
 * Bedrock RakNet UDP connections.
 */
public final class ProxiedXboxRpcSignaling extends NetherNetXboxRpcSignaling {
    private static final Logger log = LoggerFactory.getLogger(ProxiedXboxRpcSignaling.class);

    private final EventLoopGroup ownGroup;

    public static ProxiedXboxRpcSignaling create(String networkId, TokenSupplier tokens) {
        EventLoopGroup group = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
        return new ProxiedXboxRpcSignaling(networkId, tokens, group);
    }

    private ProxiedXboxRpcSignaling(String networkId, TokenSupplier tokens, EventLoopGroup group) {
        super(networkId, tokens, group, null);
        this.ownGroup = group;
    }

    @Override
    ChannelFuture connectSocket(String token, URI service, SocketAddress remote, TrustManagerFactory trust)
            throws SSLException {
        SslContext sslCtx = SslContextBuilder.forClient()
                .trustManager(trust)
                .endpointIdentificationAlgorithm("HTTPS")
                .build();
        int port = service.getPort() < 0 ? 443 : service.getPort();
        WebSocketClientHandshaker handshaker = WebSocketClientHandshakerFactory.newHandshaker(
                service, WebSocketVersion.V13, null, false,
                new DefaultHttpHeaders()
                        .add("Authorization", token)
                        .add("User-Agent", NetherNetConstants.SIGNALING_USER_AGENT)
                        .add("session-id", UUID.randomUUID().toString())
                        .add("request-id", UUID.randomUUID().toString()),
                65536, true, false, -1, false, false);

        Socks5ProxyHandler socks5 = Socks5Support.toNettyHandler();
        if (socks5 != null) {
            log.info("[NetherNet] Connecting Xbox RPC signaling via SOCKS5 ({}:{}) -> {}:{}",
                    Socks5Support.current().host, Socks5Support.current().port, service.getHost(), port);
        }

        return new Bootstrap()
                .group(ownGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ChannelPipeline p = ch.pipeline();
                        if (socks5 != null) {
                            p.addLast("socks5", socks5);
                        }
                        p.addLast(sslCtx.newHandler(ch.alloc(), service.getHost(), port));
                        p.addLast(new HttpClientCodec(), new HttpObjectAggregator(8192));
                        p.addLast("ws-handshake", new WebSocketClientProtocolHandler(handshaker, false, false));
                        p.addLast("ws-aggregator", new WebSocketFrameAggregator(128 * 1024));
                        p.addLast("handler", ProxiedXboxRpcSignaling.this);
                    }
                })
                .connect(remote);
    }
}
