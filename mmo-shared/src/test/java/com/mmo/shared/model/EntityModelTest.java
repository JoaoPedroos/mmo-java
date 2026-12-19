package com.mmo.shared.model;

import com.mmo.shared.protocol.ProtocolException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EntityModelTest {

    @Test
    void shouldResolveAllEntityTypesFromId() {
        assertEquals(4, EntityType.values().length);
        assertEquals(EntityType.PLAYER, EntityType.fromId((byte) 0x01));
        assertEquals(EntityType.MONSTER, EntityType.fromId((byte) 0x02));
        assertEquals(EntityType.NPC, EntityType.fromId((byte) 0x03));
        assertEquals(EntityType.RESOURCE_NODE, EntityType.fromId((byte) 0x04));

        assertEquals((byte) 0x01, EntityType.PLAYER.id());
        assertEquals((byte) 0x02, EntityType.MONSTER.id());
        assertEquals((byte) 0x03, EntityType.NPC.id());
        assertEquals((byte) 0x04, EntityType.RESOURCE_NODE.id());

        for (EntityType type : EntityType.values()) {
            assertEquals(type, EntityType.fromId(type.id()));
        }
    }

    @Test
    void shouldRejectInvalidEntityTypeIds() {
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x00));
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x05));
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x7F));
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x80));
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x99));
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0xFF));
    }

    @Test
    void shouldResolveAllEntityStatesFromId() {
        assertEquals(3, EntityState.values().length);
        assertEquals(EntityState.ACTIVE, EntityState.fromId((byte) 0x01));
        assertEquals(EntityState.SEALED, EntityState.fromId((byte) 0x02));
        assertEquals(EntityState.BANNED, EntityState.fromId((byte) 0x03));

        assertEquals((byte) 0x01, EntityState.ACTIVE.id());
        assertEquals((byte) 0x02, EntityState.SEALED.id());
        assertEquals((byte) 0x03, EntityState.BANNED.id());

        for (EntityState state : EntityState.values()) {
            assertEquals(state, EntityState.fromId(state.id()));
        }
    }

    @Test
    void shouldRejectInvalidEntityStateIds() {
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x00));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x04));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x7F));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x80));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x99));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0xFF));
    }
}
