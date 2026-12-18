package com.mmo.client.security;

import com.mmo.client.net.MmoTcpClient;
import com.mmo.client.world.ClientWorldState;
import com.mmo.client.world.VisualEntity;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientSecurityAdversarialTest {

    @Test
    void shouldNotDuplicateEntityWhenReceivingRepeatedSpawnForSameUuid() {
        ClientWorldState world = new ClientWorldState();
        UUID goblinId = UUID.randomUUID();

        world.applyPacket(new Packet.EntitySpawn(goblinId, EntityType.MONSTER, "Goblin", 10f, 0f, -10f, 0f, EntityState.ACTIVE));
        world.applyPacket(new Packet.EntitySpawn(goblinId, EntityType.MONSTER, "Goblin", 12f, 0f, -8f, 1.5f, EntityState.ACTIVE));

        assertEquals(1, world.entityCount());
        VisualEntity entity = world.findEntity(goblinId);
        assertNotNull(entity);
        assertEquals(12f, entity.renderX(), 1e-5f);
        assertEquals(-8f, entity.renderZ(), 1e-5f);
    }

    @Test
    void shouldKeepVisualCoordinatesFiniteAgainstInvalidDeltaAndTargetValues() {
        VisualEntity entity = new VisualEntity(
                UUID.randomUUID(),
                EntityType.MONSTER,
                "Goblin",
                EntityState.ACTIVE,
                false,
                5f,
                0f,
                -5f,
                0.5f
        );

        entity.applyAuthoritativeTarget(Float.NaN, 0f, 0f, 0f);
        entity.applyAuthoritativeTarget(0f, Float.POSITIVE_INFINITY, 0f, 0f);
        entity.applyAuthoritativeTarget(0f, 0f, Float.NEGATIVE_INFINITY, 0f);
        entity.interpolate(Float.NaN);
        entity.interpolate(Float.POSITIVE_INFINITY);
        entity.interpolate(-1.0f);
        entity.interpolate(0.0f);

        assertTrue(Float.isFinite(entity.renderX()));
        assertTrue(Float.isFinite(entity.renderY()));
        assertTrue(Float.isFinite(entity.renderZ()));
        assertTrue(Float.isFinite(entity.renderYaw()));
        assertEquals(5f, entity.renderX(), 1e-5f);
        assertEquals(-5f, entity.renderZ(), 1e-5f);
    }

    @Test
    void shouldIgnoreRepeatedAndUnknownEntityDespawnCleanly() {
        ClientWorldState world = new ClientWorldState();
        UUID id = UUID.randomUUID();
        world.applyPacket(new Packet.EntitySpawn(id, EntityType.PLAYER, "Peer", 1f, 0f, 1f, 0f, EntityState.ACTIVE));

        world.applyPacket(new Packet.EntityDespawn(UUID.randomUUID()));
        assertEquals(1, world.entityCount());

        world.applyPacket(new Packet.EntityDespawn(id));
        world.applyPacket(new Packet.EntityDespawn(id));
        assertEquals(0, world.entityCount());
    }

    @Test
    void shouldDisconnectCleanlyOnZeroLengthOrUnknownOpcodeFromHostilePeer() throws Exception {
        byte[][] payloads = {
                ByteBuffer.allocate(4).putInt(0).array(),
                ByteBuffer.allocate(5).putInt(1).put((byte) 0x7F).array()
        };

        for (byte[] payload : payloads) {
            try (ServerSocket serverSocket = new ServerSocket(0)) {
                int port = serverSocket.getLocalPort();
                Thread server = new Thread(() -> {
                    try (Socket s = serverSocket.accept()) {
                        s.getOutputStream().write(payload);
                        s.getOutputStream().flush();
                        Thread.sleep(200);
                    } catch (Exception ignored) {
                    }
                }, "qa-hostile-peer");
                server.setDaemon(true);
                server.start();

                try (MmoTcpClient client = MmoTcpClient.connect("127.0.0.1", port)) {
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                    while (client.isConnected() && System.nanoTime() < deadline) {
                        Thread.sleep(10);
                    }
                    assertFalse(client.isConnected(), "MmoTcpClient deveria encerrar conexao em frame invalido");
                }
            }
        }
    }
}
