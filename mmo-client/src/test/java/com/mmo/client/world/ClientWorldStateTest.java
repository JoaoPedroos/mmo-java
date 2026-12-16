package com.mmo.client.world;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientWorldStateTest {

    @Test
    void shouldSpawnLocalPlayerGoblinAndRemotePlayerFromServerPackets() {
        ClientWorldState world = new ClientWorldState();
        world.setLocalPlayerName("Knight");

        UUID localId = UUID.randomUUID();
        UUID goblinId = UUID.randomUUID();
        UUID peerId = UUID.randomUUID();

        world.applyPacket(new Packet.LoginSuccess(localId, 0f, 0f, 0f, 0f, 42L));
        world.applyPacket(new Packet.EntitySpawn(goblinId, EntityType.MONSTER, "Goblin", 10f, 0f, -10f, 0.5f, EntityState.ACTIVE));
        world.applyPacket(new Packet.EntitySpawn(peerId, EntityType.PLAYER, "Mage", 2f, 0f, 3f, 1.0f, EntityState.ACTIVE));

        assertEquals(3, world.entityCount());
        assertEquals(42L, world.lastServerTick());

        VisualEntity local = world.localPlayer();
        assertNotNull(local);
        assertTrue(local.isLocalPlayer());
        assertEquals("Knight", local.name());
        assertEquals(EntityType.PLAYER, local.entityType());

        VisualEntity goblin = world.findEntity(goblinId);
        assertNotNull(goblin);
        assertFalse(goblin.isLocalPlayer());
        assertEquals(EntityType.MONSTER, goblin.entityType());
        assertEquals(10f, goblin.renderX(), 1e-5f);
        assertEquals(-10f, goblin.renderZ(), 1e-5f);
    }

    @Test
    void shouldInterpolatePositionSmoothlyAndTakeShortestYawPathAcrossPiBoundary() {
        ClientWorldState world = new ClientWorldState();
        UUID goblinId = UUID.randomUUID();
        world.applyPacket(new Packet.EntitySpawn(goblinId, EntityType.MONSTER, "Goblin", 0f, 0f, 0f, 3.0f, EntityState.ACTIVE));

        // Atualiza alvo proximo com yaw cruzando fronteira +PI / -PI (3.0 -> -3.0 = +0.283 rad)
        world.applyPacket(new Packet.EntityPosition(goblinId, 2.0f, 0f, -2.0f, -3.0f));

        world.update(1.0f / 60.0f);
        VisualEntity goblin = world.findEntity(goblinId);
        assertNotNull(goblin);

        // Deve ter avancado parcialmente (nao teleportou instantaneamente)
        assertTrue(goblin.renderX() > 0.0f && goblin.renderX() < 2.0f);
        assertTrue(goblin.renderZ() < 0.0f && goblin.renderZ() > -2.0f);
        // Deve ter girado pelo caminho curto perto de +-PI, nunca passando por 0
        assertTrue(Math.abs(goblin.renderYaw()) > 2.9f);

        // Apos varios frames converge para o alvo exato
        for (int i = 0; i < 120; i++) {
            world.update(1.0f / 60.0f);
        }
        assertEquals(2.0f, goblin.renderX(), 1e-3f);
        assertEquals(-2.0f, goblin.renderZ(), 1e-3f);
        assertEquals(-3.0f, goblin.renderYaw(), 1e-2f);
    }

    @Test
    void shouldSnapImmediatelyWhenServerReportsLargeTeleport() {
        ClientWorldState world = new ClientWorldState();
        UUID entityId = UUID.randomUUID();
        world.applyPacket(new Packet.EntitySpawn(entityId, EntityType.PLAYER, "Hero", 0f, 0f, 0f, 0f, EntityState.ACTIVE));

        world.applyPacket(new Packet.EntityPosition(entityId, 30.0f, 0f, -25.0f, 1.5f));
        VisualEntity entity = world.findEntity(entityId);
        assertNotNull(entity);
        assertEquals(30.0f, entity.renderX(), 1e-5f);
        assertEquals(-25.0f, entity.renderZ(), 1e-5f);
        assertEquals(1.5f, entity.renderYaw(), 1e-5f);
    }

    @Test
    void shouldDespawnEntityAndSafelyIgnoreUnknownPositionUpdates() {
        ClientWorldState world = new ClientWorldState();
        UUID entityId = UUID.randomUUID();
        world.applyPacket(new Packet.EntitySpawn(entityId, EntityType.MONSTER, "Goblin", 5f, 0f, 5f, 0f, EntityState.ACTIVE));

        world.applyPacket(new Packet.EntityPosition(UUID.randomUUID(), 1f, 0f, 1f, 0f));
        assertEquals(1, world.entityCount());

        world.applyPacket(new Packet.EntityDespawn(entityId));
        assertEquals(0, world.entityCount());
        assertNull(world.findEntity(entityId));
    }
}
