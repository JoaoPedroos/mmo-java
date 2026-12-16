package com.mmo.server.net;

import com.mmo.server.world.SessionSender;
import com.mmo.shared.protocol.Packet;
import io.netty.channel.Channel;

import java.util.Objects;

public final class NettySessionSender implements SessionSender {

    private final Channel channel;

    public NettySessionSender(Channel channel) {
        this.channel = Objects.requireNonNull(channel, "channel");
    }

    @Override
    public void send(Packet packet) {
        if (packet != null && channel.isActive()) {
            channel.writeAndFlush(packet);
        }
    }

    @Override
    public void close() {
        if (channel.isOpen()) {
            channel.close();
        }
    }
}
