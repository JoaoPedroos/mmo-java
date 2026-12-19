package com.mmo.shared.model;

import com.mmo.shared.protocol.ProtocolException;

public enum EntityType {
    PLAYER((byte) 0x01),
    MONSTER((byte) 0x02),
    NPC((byte) 0x03),
    RESOURCE_NODE((byte) 0x04);

    private static final EntityType[] BY_ID = new EntityType[256];

    static {
        for (EntityType type : values()) {
            int index = Byte.toUnsignedInt(type.id);
            if (BY_ID[index] != null) {
                throw new IllegalStateException("EntityType ID duplicado: " + index);
            }
            BY_ID[index] = type;
        }
    }

    private final byte id;

    EntityType(byte id) {
        this.id = id;
    }

    public byte id() {
        return id;
    }

    public static EntityType fromId(byte id) {
        EntityType type = BY_ID[Byte.toUnsignedInt(id)];
        if (type == null) {
            throw new ProtocolException("EntityType desconhecido: 0x" + String.format("%02X", id));
        }
        return type;
    }
}
