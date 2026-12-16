package com.mmo.server.world;

import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfigLoader;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameWorldTest {

    private static final UUID GOBLIN_UUID = UUID.fromString("00000000-0000-4000-8000-000000000101");

    private WorldConfig config;
    private GameWorld world;

    @BeforeEach
    void setUp() throws IOException {
        config = WorldConfigLoader.loadDefault();
        world = new GameWorld(config, new Random(42L));
    }

    @Test
    void shouldHandleMultiPlayerLoginSpawnsAndDisconnectDespawn() {
        UUID sessionA = UUID.randomUUID();
        UUID playerAId = UUID.randomUUID();
        RecordingSender senderA = new RecordingSender();

        world.enqueue(new ServerCommand.Login(sessionA, playerAId, 1, "HeroA", EntityState.ACTIVE, senderA));
        world.tick();

        assertEquals(1, world.playerCount());
        assertEquals(2, senderA.sent.size()); // LoginSuccess + Goblin EntitySpawn
        assertTrue(senderA.sent.get(0) instanceof Packet.LoginSuccess);
        Packet.LoginSuccess loginA = (Packet.LoginSuccess) senderA.sent.get(0);
        assertEquals(playerAId, loginA.playerEntityId());
        assertEquals(1L, loginA.serverTick());

        assertTrue(senderA.sent.get(1) instanceof Packet.EntitySpawn);
        Packet.EntitySpawn goblinSpawn = (Packet.EntitySpawn) senderA.sent.get(1);
        assertEquals(GOBLIN_UUID, goblinSpawn.entityId());
        assertEquals(EntityType.MONSTER, goblinSpawn.entityType());
        assertEquals("Goblin", goblinSpawn.name());

        // Segundo jogador entra
        senderA.sent.clear();
        UUID sessionB = UUID.randomUUID();
        UUID playerBId = UUID.randomUUID();
        RecordingSender senderB = new RecordingSender();

        world.enqueue(new ServerCommand.Login(sessionB, playerBId, 1, "HeroB", EntityState.ACTIVE, senderB));
        world.tick();

        assertEquals(2, world.playerCount());
        // HeroA recebeu spawn do HeroB
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(playerBId) && s.entityType() == EntityType.PLAYER));
        // HeroB recebeu LoginSuccess + spawn do HeroA + spawn do Goblin
        assertTrue(senderB.sent.stream().anyMatch(p ->
                p instanceof Packet.LoginSuccess l && l.playerEntityId().equals(playerBId)));
        assertTrue(senderB.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(playerAId)));
        assertTrue(senderB.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(GOBLIN_UUID)));

        // HeroB desconecta
        senderA.sent.clear();
        world.enqueue(new ServerCommand.Disconnect(sessionB));
        world.tick();

        assertEquals(1, world.playerCount());
        assertNull(world.findPlayerById(playerBId));
        assertTrue(senderA.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityDespawn d && d.entityId().equals(playerBId)));
    }

    @Test
    void shouldClampPlayerSpeedAndIgnoreFlyAndFloodAttempts() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();

        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "SpeedTester", EntityState.ACTIVE, sender));
        world.tick();
        sender.sent.clear();

        // Inunda 50 pedidos de teleporte/fly no mesmo tick
        for (int i = 0; i < 50; i++) {
            world.enqueue(new ServerCommand.Move(sessionId, 500.0f, 120.0f, 0.0f));
        }
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        assertNotNull(player);
        assertEquals(world.maxPlayerStepPerTick(), player.x(), 1e-4f);
        assertEquals(0.0f, player.y(), 1e-6f); // Mantem no chao autoritativo
        assertEquals(0.0f, player.z(), 1e-4f);
        assertTrue(sender.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityPosition pos && pos.entityId().equals(playerId)));
    }

    @Test
    void shouldRejectLoginAndActionsForSealedOrBannedEntities() {
        RecordingSender sealedSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(UUID.randomUUID(), UUID.randomUUID(), 1, "SealedHero", EntityState.SEALED, sealedSender));

        RecordingSender bannedSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(UUID.randomUUID(), UUID.randomUUID(), 1, "BannedHero", EntityState.BANNED, bannedSender));

        world.tick();

        assertEquals(0, world.playerCount());
        assertTrue(sealedSender.closed);
        assertTrue(bannedSender.closed);

        // Jogador ACTIVE que passa a SEALED nao pode mais se mover nem enviar chat
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender activeSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "ActiveHero", EntityState.ACTIVE, activeSender));
        world.tick();
        activeSender.sent.clear();

        world.enqueue(new ServerCommand.UpdatePlayerState(playerId, EntityState.SEALED));
        world.enqueue(new ServerCommand.Move(sessionId, 10.0f, 0.0f, 0.0f));
        world.enqueue(new ServerCommand.Chat(sessionId, "Nao deveria enviar"));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        assertEquals(EntityState.SEALED, player.state());
        assertEquals(0.0f, player.x(), 1e-6f);
        assertFalse(activeSender.sent.stream().anyMatch(p -> p instanceof Packet.ChatMessage));
    }

    @Test
    void shouldPatrolGoblinDeterministicallyWithinPatrolRadiusAndBroadcastPositions() {
        UUID sessionId = UUID.randomUUID();
        RecordingSender observer = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, UUID.randomUUID(), 1, "Observer", EntityState.ACTIVE, observer));
        world.tick();
        observer.sent.clear();

        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(goblin);
        assertEquals(MobAiState.IDLE, goblin.aiState());

        boolean sawPatrolState = false;
        boolean returnedToIdle = false;
        float maxDistFromSpawn = 0.0f;

        for (int t = 0; t < 200; t++) {
            world.tick();
            float dist = (float) Math.sqrt(goblin.distanceSquaredToSpawn());
            maxDistFromSpawn = Math.max(maxDistFromSpawn, dist);
            if (goblin.aiState() == MobAiState.PATROL) {
                sawPatrolState = true;
            } else if (sawPatrolState && goblin.aiState() == MobAiState.IDLE) {
                returnedToIdle = true;
                break;
            }
        }

        assertTrue(sawPatrolState, "Goblin deveria entrar em PATROL apos pausa IDLE");
        assertTrue(returnedToIdle, "Goblin deveria concluir o waypoint e retornar para IDLE");
        assertTrue(maxDistFromSpawn <= goblin.template().patrolRadius() + 0.01f,
                "Goblin nao pode sair do raio de patrulha");
        assertTrue(observer.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityPosition pos && pos.entityId().equals(GOBLIN_UUID)));
    }

    @Test
    void shouldChasePlayerInAggroRadiusAndReturnOnLeash() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "Bait", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(player);
        assertNotNull(goblin);

        // Posiciona jogador dentro do raio de aggro (6.0 u) do spawn (10, -10)
        player.setPosition(10.0f, 0.0f, -6.0f, 0.0f);
        world.tick();
        assertEquals(MobAiState.CHASE, goblin.aiState());

        // Afasta jogador alem do leashRadius (16.0 u) e simula perseguicao ate exceder leash
        player.setPosition(-20.0f, 0.0f, -10.0f, 0.0f);
        boolean enteredReturn = false;
        for (int t = 0; t < 120; t++) {
            world.tick();
            if (goblin.aiState() == MobAiState.RETURN) {
                enteredReturn = true;
                break;
            }
        }
        assertTrue(enteredReturn, "Goblin deveria acionar RETURN ao ultrapassar leashRadius");

        // Continua simulando ate voltar ao spawn e resetar para IDLE
        boolean backAtSpawn = false;
        for (int t = 0; t < 120; t++) {
            world.tick();
            if (goblin.aiState() == MobAiState.IDLE) {
                backAtSpawn = true;
                break;
            }
        }
        assertTrue(backAtSpawn, "Goblin deveria retornar ao spawnPoint e voltar para IDLE");
        assertEquals(goblin.maxHp(), goblin.hp());
    }

    @Test
    void shouldDespawnAndRespawnGoblinWhenDead() {
        UUID sessionId = UUID.randomUUID();
        RecordingSender observer = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, UUID.randomUUID(), 1, "Observer", EntityState.ACTIVE, observer));
        world.tick();
        observer.sent.clear();

        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(goblin);

        goblin.setHp(0);
        world.tick();

        assertEquals(MobAiState.DEAD, goblin.aiState());
        assertTrue(observer.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityDespawn d && d.entityId().equals(GOBLIN_UUID)));

        observer.sent.clear();
        int respawnTicks = goblin.template().respawnSeconds() * world.tickRateHz();
        for (int t = 0; t < respawnTicks; t++) {
            world.tick();
        }

        assertEquals(MobAiState.IDLE, goblin.aiState());
        assertEquals(goblin.maxHp(), goblin.hp());
        assertEquals(goblin.spawnX(), goblin.x(), 1e-4f);
        assertEquals(goblin.spawnZ(), goblin.z(), 1e-4f);
        assertTrue(observer.sent.stream().anyMatch(p ->
                p instanceof Packet.EntitySpawn s && s.entityId().equals(GOBLIN_UUID)));
    }

    private static final class RecordingSender implements SessionSender {
        final List<Packet> sent = new ArrayList<>();
        boolean closed = false;

        @Override
        public void send(Packet packet) {
            sent.add(packet);
        }

        @Override
        public void close() {
            closed = true;
        }
    }
}
