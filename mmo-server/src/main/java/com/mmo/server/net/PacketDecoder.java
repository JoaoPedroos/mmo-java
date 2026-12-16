package com.mmo.server.net;

import com.mmo.shared.protocol.Packet;
import com.mmo.shared.protocol.PacketCodec;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;

import java.util.List;

/**
 * Converte frames completos recortados por {@code LengthFieldBasedFrameDecoder}
 * em {@link Packet} usando o codec oficial do {@code mmo-shared}.
 */
public final class PacketDecoder extends MessageToMessageDecoder<ByteBuf> {

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf msg, List<Object> out) {
        byte[] frame = new byte[msg.readableBytes()];
        msg.readBytes(frame);
        Packet packet = PacketCodec.decode(frame);
        out.add(packet);
    }
}
