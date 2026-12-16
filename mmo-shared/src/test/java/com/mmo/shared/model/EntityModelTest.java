package com.mmo.shared.model;

import com.mmo.shared.protocol.ProtocolException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EntityModelTest {

    @Test
    void shouldResolveAllEntityTypesFromId() {
        assertEquals(EntityType.PLAYER, EntityType.fromId((byte) 0x01));
        assertEquals(EntityType.MONSTER, EntityType.fromId((byte) 0x02));
        assertEquals(EntityType.NPC, EntityType.fromId((byte) 0x03));

        assertEquals((byte) 0x01, EntityType.PLAYER.id());
        assertEquals((byte) 0x02, EntityType.MONSTER.id());
        assertEquals((byte) 0x03, EntityType.NPC.id());
    }

    @Test
    void shouldRejectInvalidEntityTypeIds() {
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x00));
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x04));
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x7F));
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0xFF));
    }

    @Test
    void shouldResolveAllEntityStatesFromId() {
        assertEquals(EntityState.ACTIVE, EntityState.fromId((byte) 0x01));
        assertEquals(EntityState.SEALED, EntityState.fromId((byte) 0x02));
        assertEquals(EntityState.BANNED, EntityState.fromId((byte) 0x03));

        assertEquals((byte) 0x01, EntityState.ACTIVE.id());
        assertEquals((byte) 0x02, EntityState.SEALED.id());
        assertEquals((byte) 0x03, EntityState.BANNED.id());
    }

    @Test
    void shouldRejectInvalidEntityStateIds() {
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x00));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x04));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x7F));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0xFF));
    }
}
