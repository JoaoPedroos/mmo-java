package com.mmo.shared.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Formato binario do frame na rede (Big-Endian):
 * [4 bytes: bodyLength] [1 byte: opcode] [N bytes: payload]
 */
public final class PacketCodec {

    public static final int HEADER_SIZE = Integer.BYTES;
    public static final int MAX_PACKET_SIZE = 4096;

    private PacketCodec() {
    }

    public static byte[] encode(Packet packet) {
        if (packet == null) {
            throw new ProtocolException("Pacote nao pode ser nulo.");
        }

        return switch (packet) {
            case Packet.Handshake p -> {
                byte[] nameBytes = p.clientName().getBytes(StandardCharsets.UTF_8);
                int bodySize = 1 + Integer.BYTES + Short.BYTES + nameBytes.length;
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                buf.putInt(p.protocolVersion());
                writeBytesWithLength(buf, nameBytes);
                yield buf.array();
            }
            case Packet.MoveRequest p -> {
                int bodySize = 1 + (Float.BYTES * 3);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                buf.putFloat(p.targetX());
                buf.putFloat(p.targetY());
                buf.putFloat(p.targetZ());
                yield buf.array();
            }
            case Packet.EntityPosition p -> {
                int bodySize = 1 + Long.BYTES + (Float.BYTES * 4);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                buf.putLong(p.entityId());
                buf.putFloat(p.x());
                buf.putFloat(p.y());
                buf.putFloat(p.z());
                buf.putFloat(p.yaw());
                yield buf.array();
            }
            case Packet.ChatMessage p -> {
                byte[] senderBytes = p.sender().getBytes(StandardCharsets.UTF_8);
                byte[] msgBytes = p.message().getBytes(StandardCharsets.UTF_8);
                int bodySize = 1 + Short.BYTES + senderBytes.length + Short.BYTES + msgBytes.length;
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeBytesWithLength(buf, senderBytes);
                writeBytesWithLength(buf, msgBytes);
                yield buf.array();
            }
        };
    }

    public static Packet decode(byte[] frame) {
        if (frame == null || frame.length < HEADER_SIZE + 1) {
            throw new ProtocolException("Frame incompleto ou nulo.");
        }

        ByteBuffer buf = ByteBuffer.wrap(frame);
        int bodyLength = buf.getInt();

        if (bodyLength < 1 || bodyLength > MAX_PACKET_SIZE) {
            throw new ProtocolException("Tamanho de pacote fora dos limites: " + bodyLength);
        }
        if (buf.remaining() != bodyLength) {
            throw new ProtocolException(
                    "Frame inconsistente: esperado " + bodyLength + " bytes, recebido " + buf.remaining()
            );
        }

        PacketType type = PacketType.fromOpcode(buf.get());

        Packet packet = switch (type) {
            case HANDSHAKE -> {
                requireRemaining(buf, Integer.BYTES);
                int version = buf.getInt();
                String clientName = readString(buf, Packet.MAX_NAME_BYTES);
                yield new Packet.Handshake(version, clientName);
            }
            case MOVE_REQUEST -> {
                requireRemaining(buf, Float.BYTES * 3);
                yield new Packet.MoveRequest(buf.getFloat(), buf.getFloat(), buf.getFloat());
            }
            case ENTITY_POSITION -> {
                requireRemaining(buf, Long.BYTES + (Float.BYTES * 4));
                yield new Packet.EntityPosition(
                        buf.getLong(), buf.getFloat(), buf.getFloat(), buf.getFloat(), buf.getFloat()
                );
            }
            case CHAT_MESSAGE -> {
                String sender = readString(buf, Packet.MAX_NAME_BYTES);
                String message = readString(buf, Packet.MAX_MESSAGE_BYTES);
                yield new Packet.ChatMessage(sender, message);
            }
        };

        if (buf.hasRemaining()) {
            throw new ProtocolException("Bytes extras inesperados no final do pacote: " + buf.remaining());
        }

        return packet;
    }

    private static ByteBuffer allocateFrame(int bodySize, PacketType type) {
        if (bodySize > MAX_PACKET_SIZE) {
            throw new ProtocolException("Pacote excede o tamanho maximo permitido: " + bodySize);
        }
        ByteBuffer buf = ByteBuffer.allocate(HEADER_SIZE + bodySize);
        buf.putInt(bodySize);
        buf.put(type.opcode());
        return buf;
    }

    private static void writeBytesWithLength(ByteBuffer buf, byte[] bytes) {
        buf.putShort((short) bytes.length);
        buf.put(bytes);
    }

    private static String readString(ByteBuffer buf, int maxUtf8Bytes) {
        requireRemaining(buf, Short.BYTES);
        int len = Short.toUnsignedInt(buf.getShort());
        if (len == 0 || len > maxUtf8Bytes) {
            throw new ProtocolException("Comprimento de string invalido: " + len);
        }
        requireRemaining(buf, len);
        byte[] bytes = new byte[len];
        buf.get(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void requireRemaining(ByteBuffer buf, int needed) {
        if (buf.remaining() < needed) {
            throw new ProtocolException(
                    "Payload truncado: precisava de " + needed + " bytes, restam " + buf.remaining()
            );
        }
    }
}