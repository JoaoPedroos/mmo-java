package com.mmo.shared.protocol;

import java.nio.charset.StandardCharsets;

public sealed interface Packet permits
        Packet.Handshake,
        Packet.MoveRequest,
        Packet.EntityPosition,
        Packet.ChatMessage {

    int MAX_NAME_BYTES = 32;
    int MAX_MESSAGE_BYTES = 256;

    PacketType type();

    record Handshake(int protocolVersion, String clientName) implements Packet {
        public Handshake {
            if (protocolVersion <= 0) {
                throw new ProtocolException("Versao de protocolo invalida: " + protocolVersion);
            }
            validateText("clientName", clientName, MAX_NAME_BYTES);
        }

        @Override
        public PacketType type() {
            return PacketType.HANDSHAKE;
        }
    }

    record MoveRequest(float targetX, float targetY, float targetZ) implements Packet {
        public MoveRequest {
            validateFinite("targetX", targetX);
            validateFinite("targetY", targetY);
            validateFinite("targetZ", targetZ);
        }

        @Override
        public PacketType type() {
            return PacketType.MOVE_REQUEST;
        }
    }

    record EntityPosition(long entityId, float x, float y, float z, float yaw) implements Packet {
        public EntityPosition {
            if (entityId <= 0) {
                throw new ProtocolException("entityId deve ser positivo: " + entityId);
            }
            validateFinite("x", x);
            validateFinite("y", y);
            validateFinite("z", z);
            validateFinite("yaw", yaw);
        }

        @Override
        public PacketType type() {
            return PacketType.ENTITY_POSITION;
        }
    }

    record ChatMessage(String sender, String message) implements Packet {
        public ChatMessage {
            validateText("sender", sender, MAX_NAME_BYTES);
            validateText("message", message, MAX_MESSAGE_BYTES);
        }

        @Override
        public PacketType type() {
            return PacketType.CHAT_MESSAGE;
        }
    }

    private static void validateFinite(String field, float value) {
        if (!Float.isFinite(value)) {
            throw new ProtocolException("Campo " + field + " nao pode ser NaN ou Infinity.");
        }
    }

    private static void validateText(String field, String value, int maxBytes) {
        if (value == null || value.isBlank()) {
            throw new ProtocolException("Campo " + field + " nao pode ser nulo ou vazio.");
        }
        int byteLength = value.getBytes(StandardCharsets.UTF_8).length;
        if (byteLength > maxBytes) {
            throw new ProtocolException(
                    "Campo " + field + " excede o limite de " + maxBytes + " bytes UTF-8."
            );
        }
    }
}