package com.mmo.server.net;

import com.mmo.server.world.GameWorld;
import com.mmo.shared.protocol.PacketCodec;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;

import java.net.InetSocketAddress;
import java.util.Objects;

public final class MmoNettyServer implements AutoCloseable {

    public static final int DEFAULT_PORT = 7777;
    private static final int MAX_FRAME_LENGTH = PacketCodec.HEADER_SIZE + PacketCodec.MAX_PACKET_SIZE;

    private final GameWorld world;
    private final int configuredPort;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;

    public MmoNettyServer(GameWorld world, int port) {
        this.world = Objects.requireNonNull(world, "world");
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Porta invalida: " + port);
        }
        this.configuredPort = port;
    }

    public int start() throws InterruptedException {
        if (serverChannel != null && serverChannel.isActive()) {
            return boundPort();
        }

        bossGroup = new NioEventLoopGroup(1);
        workerGroup = new NioEventLoopGroup();

        try {
            ServerBootstrap bootstrap = new ServerBootstrap()
                    .group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_BACKLOG, 128)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ch.pipeline().addLast(
                                    new LengthFieldBasedFrameDecoder(
                                            MAX_FRAME_LENGTH,
                                            0,
                                            PacketCodec.HEADER_SIZE,
                                            0,
                                            0
                                    ),
                                    new PacketDecoder(),
                                    new PacketEncoder(),
                                    new ClientSessionHandler(world)
                            );
                        }
                    });

            serverChannel = bootstrap.bind(configuredPort).sync().channel();
            return boundPort();
        } catch (Throwable t) {
            close();
            throw t;
        }
    }

    public int boundPort() {
        if (serverChannel == null) {
            return -1;
        }
        return ((InetSocketAddress) serverChannel.localAddress()).getPort();
    }

    public void awaitShutdown() throws InterruptedException {
        if (serverChannel != null) {
            serverChannel.closeFuture().sync();
        }
    }

    @Override
    public void close() {
        if (serverChannel != null) {
            serverChannel.close().syncUninterruptibly();
            serverChannel = null;
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully().syncUninterruptibly();
            workerGroup = null;
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully().syncUninterruptibly();
            bossGroup = null;
        }
    }
}
