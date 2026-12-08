package com.mmo.shared.protocol;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PacketCodecTest {

    @Test
    void shouldEncodeAndDecodeHandshake() {
        Packet.Handshake original = new Packet.Handshake(1, "ClienteAlpha");
        byte[] bytes = PacketCodec.encode(original);
        Packet decoded = PacketCodec.decode(bytes);
        assertEquals(original, decoded);
    }

    @Test
    void shouldEncodeAndDecodeMoveRequest() {
        Packet.MoveRequest original = new Packet.MoveRequest(120.5f, 0.0f, -45.25f);
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
    }

    @Test
    void shouldEncodeAndDecodeEntityPosition() {
        Packet.EntityPosition original = new Packet.EntityPosition(42L, 10.0f, 2.5f, 33.1f, 1.57f);
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
    }

    @Test
    void shouldEncodeAndDecodeUtf8ChatMessage() {
        Packet.ChatMessage original = new Packet.ChatMessage("João", "Bora fazer raid em Gludio!");
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
    }

    @Test
    void shouldRejectNaNCoordinates() {
        assertThrows(ProtocolException.class, () -> new Packet.MoveRequest(Float.NaN, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.MoveRequest(0f, Float.POSITIVE_INFINITY, 0f));
    }

    @Test
    void shouldRejectUnknownOpcode() {
        byte[] frame = ByteBuffer.allocate(5)
                .putInt(1)
                .put((byte) 0x7F)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(frame));
    }

    @Test
    void shouldRejectOversizedFrameDeclaration() {
        byte[] frame = ByteBuffer.allocate(5)
                .putInt(PacketCodec.MAX_PACKET_SIZE + 1)
                .put(PacketType.HANDSHAKE.opcode())
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(frame));
    }

    @Test
    void shouldRejectTruncatedPayload() {
        byte[] frame = ByteBuffer.allocate(9)
                .putInt(5)
                .put(PacketType.MOVE_REQUEST.opcode())
                .putFloat(10.0f) // Faltam targetY e targetZ
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(frame));
    }

    @Test
    void shouldRejectTrailingBytes() {
        byte[] valid = PacketCodec.encode(new Packet.MoveRequest(1f, 2f, 3f));
        ByteBuffer tampered = ByteBuffer.allocate(valid.length + 1);
        tampered.putInt(valid.length - 4 + 1); // Declara 1 byte extra
        tampered.put(valid, 4, valid.length - 4);
        tampered.put((byte) 0x00); // Byte lixo
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(tampered.array()));
    }
}