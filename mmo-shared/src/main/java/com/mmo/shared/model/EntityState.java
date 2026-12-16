package com.mmo.shared.model;

import com.mmo.shared.protocol.ProtocolException;

public enum EntityState {
    ACTIVE((byte) 0x01),
    SEALED((byte) 0x02),
    BANNED((byte) 0x03);

    private static final EntityState[] BY_ID = new EntityState[256];

    static {
        for (EntityState state : values()) {
            int index = Byte.toUnsignedInt(state.id);
            if (BY_ID[index] != null) {
                throw new IllegalStateException("EntityState ID duplicado: " + index);
            }
            BY_ID[index] = state;
        }
    }

    private final byte id;

    EntityState(byte id) {
        this.id = id;
    }

    public byte id() {
        return id;
    }

    public static EntityState fromId(byte id) {
        EntityState state = BY_ID[Byte.toUnsignedInt(id)];
        if (state == null) {
            throw new ProtocolException("EntityState desconhecido: 0x" + String.format("%02X", id));
        }
        return state;
    }
}
