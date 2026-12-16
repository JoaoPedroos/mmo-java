package com.mmo.server.net;

import com.mmo.shared.protocol.Packet;
import com.mmo.shared.protocol.PacketCodec;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * Serializa {@link Packet} no formato binario Big-Endian do {@code mmo-shared}.
 */
public final class PacketEncoder extends MessageToByteEncoder<Packet> {

    @Override
    protected void encode(ChannelHandlerContext ctx, Packet msg, ByteBuf out) {
        byte[] encoded = PacketCodec.encode(msg);
        out.writeBytes(encoded);
    }
}
