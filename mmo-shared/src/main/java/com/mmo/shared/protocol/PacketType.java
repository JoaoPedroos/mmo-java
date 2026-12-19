package com.mmo.shared.protocol;

public enum PacketType {
    HANDSHAKE((byte) 0x01),
    MOVE_REQUEST((byte) 0x02),
    ENTITY_POSITION((byte) 0x03),
    CHAT_MESSAGE((byte) 0x04),
    LOGIN_SUCCESS((byte) 0x05),
    ENTITY_SPAWN((byte) 0x10),
    ENTITY_DESPAWN((byte) 0x11),
    ATTACK_REQUEST((byte) 0x20),
    ENTITY_VITALS((byte) 0x21),
    COMBAT_HIT((byte) 0x22),
    INTERACT_REQUEST((byte) 0x23),
    PLAYER_PROGRESSION((byte) 0x24);

    // Tabela de lookup direto O(1) para decodificacao em alta frequencia
    private static final PacketType[] BY_OPCODE = new PacketType[256];

    static {
        for (PacketType type : values()) {
            int index = Byte.toUnsignedInt(type.opcode);
            if (BY_OPCODE[index] != null) {
                throw new IllegalStateException("Opcode duplicado: " + index);
            }
            BY_OPCODE[index] = type;
        }
    }

    private final byte opcode;

    PacketType(byte opcode) {
        this.opcode = opcode;
    }

    public byte opcode() {
        return opcode;
    }

    public static PacketType fromOpcode(byte opcode) {
        PacketType type = BY_OPCODE[Byte.toUnsignedInt(opcode)];
        if (type == null) {
            throw new ProtocolException("Opcode desconhecido: 0x" + String.format("%02X", opcode));
        }
        return type;
    }
}
