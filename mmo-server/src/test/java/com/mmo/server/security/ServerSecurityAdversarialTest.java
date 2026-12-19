package com.mmo.server.security;

import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfigLoader;
import com.mmo.server.net.ClientSessionHandler;
import com.mmo.server.net.PacketDecoder;
import com.mmo.server.net.PacketEncoder;
import com.mmo.server.world.GameWorld;
import com.mmo.server.world.MobAiState;
import com.mmo.server.world.MobEntity;
import com.mmo.server.world.PlayerEntity;
import com.mmo.server.world.ServerCommand;
import com.mmo.server.world.SessionSender;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import com.mmo.shared.protocol.PacketCodec;
import com.mmo.shared.protocol.PacketType;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerSecurityAdversarialTest {

    private static final UUID GOBLIN_UUID = UUID.fromString("00000000-0000-4000-8000-000000000101");
    private static final int MAX_FRAME_LENGTH = PacketCodec.HEADER_SIZE + PacketCodec.MAX_PACKET_SIZE;

    private GameWorld world;

    @BeforeEach
    void setUp() throws IOException {
        WorldConfig config = WorldConfigLoader.loadDefault();
        world = new GameWorld(config, new Random(1337L));
    }

    @Test
    void shouldCloseChannelOnMoveOrChatBeforeHandshake() {
        EmbeddedChannel moveBeforeAuth = newServerChannel();
        moveBeforeAuth.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.MoveRequest(1f, 0f, 1f))));
        world.tick();
        assertFalse(moveBeforeAuth.isActive());
        assertEquals(0, world.playerCount());

        EmbeddedChannel chatBeforeAuth = newServerChannel();
        chatBeforeAuth.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.ChatMessage("Spoof", "Hi"))));
        world.tick();
        assertFalse(chatBeforeAuth.isActive());
        assertEquals(0, world.playerCount());
    }

    @Test
    void shouldCloseChannelOnDuplicateHandshake() {
        EmbeddedChannel ch = newServerChannel();
        ch.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.Handshake(1, "Hero1"))));
        world.tick();
        assertEquals(1, world.playerCount());

        ch.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.Handshake(1, "Hero1"))));
        world.tick();

        assertFalse(ch.isActive());
        assertEquals(0, world.playerCount());
    }

    @Test
    void shouldCloseChannelWhenClientSpoofsServerToClientPackets() {
        UUID id = UUID.randomUUID();
        List<Packet> spoofedPackets = List.of(
                new Packet.LoginSuccess(id, 0f, 0f, 0f, 0f, 1L),
                new Packet.EntityPosition(id, 5f, 0f, 5f, 0f),
                new Packet.EntitySpawn(id, EntityType.MONSTER, "FakeBoss", 0f, 0f, 0f, 0f, EntityState.ACTIVE),
                new Packet.EntityDespawn(id)
        );

        for (Packet spoofed : spoofedPackets) {
            EmbeddedChannel ch = newServerChannel();
            ch.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.Handshake(1, "Spoofer"))));
            world.tick();
            assertTrue(ch.isActive());

            ch.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(spoofed)));
            world.tick();
            assertFalse(ch.isActive(), "Pacote S->C forjado deve fechar sessao: " + spoofed.type());
        }
        assertEquals(0, world.playerCount());
    }

    @ParameterizedTest
    @ValueSource(floats = {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY})
    void shouldRejectNonFiniteMoveFrameWithoutDisruptingHealthyPlayers(float hostileCoord) {
        EmbeddedChannel healthy = newServerChannel();
        healthy.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.Handshake(1, "HealthyPlayer"))));
        world.tick();
        drainOutbound(healthy);
        assertEquals(1, world.playerCount());

        EmbeddedChannel attacker = newServerChannel();
        attacker.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.Handshake(1, "Attacker"))));
        world.tick();
        assertEquals(2, world.playerCount());

        byte[] forgedMove = ByteBuffer.allocate(4 + 1 + 12)
                .putInt(13)
                .put(PacketType.MOVE_REQUEST.opcode())
                .putFloat(hostileCoord)
                .putFloat(0.0f)
                .putFloat(0.0f)
                .array();
        attacker.writeInbound(Unpooled.wrappedBuffer(forgedMove));
        world.tick();

        assertFalse(attacker.isActive());
        assertTrue(healthy.isActive());
        assertEquals(1, world.playerCount());

        healthy.close();
        world.tick();
    }

    @Test
    void shouldRejectMalformedOversizedZeroNegativeUnknownAndTrailingFrames() {
        List<byte[]> hostileFrames = List.of(
                ByteBuffer.allocate(4).putInt(0).array(),
                ByteBuffer.allocate(5).putInt(-1).put(PacketType.HANDSHAKE.opcode()).array(),
                ByteBuffer.allocate(5).putInt(PacketCodec.MAX_PACKET_SIZE + 1).put(PacketType.HANDSHAKE.opcode()).array(),
                ByteBuffer.allocate(5).putInt(1).put((byte) 0x7F).array(),
                ByteBuffer.allocate(9).putInt(5).put(PacketType.MOVE_REQUEST.opcode()).putFloat(1.0f).array(),
                ByteBuffer.allocate(18).putInt(14).put(PacketType.MOVE_REQUEST.opcode())
                        .putFloat(1f).putFloat(2f).putFloat(3f).put((byte) 0xAA).array()
        );

        for (byte[] raw : hostileFrames) {
            EmbeddedChannel ch = newServerChannel();
            ch.writeInbound(Unpooled.wrappedBuffer(raw));
            world.tick();
            assertFalse(ch.isActive(), "Frame malicioso deveria encerrar o canal");
        }
        assertEquals(0, world.playerCount());
    }

    @Test
    void shouldRejectUnsupportedProtocolVersionEvenWithPipelinedMove() {
        EmbeddedChannel ch = newServerChannel();
        byte[] badHandshake = PacketCodec.encode(new Packet.Handshake(99, "FutureClient"));
        byte[] move = PacketCodec.encode(new Packet.MoveRequest(10f, 0f, 10f));
        ch.writeInbound(Unpooled.wrappedBuffer(badHandshake, move));
        world.tick();

        assertFalse(ch.isActive());
        assertEquals(0, world.playerCount());
    }

    @Test
    void shouldPreventDiagonalBurstSpeedhackFlyAndOutOfBoundsOver20Ticks() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "SpeedHacker", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        assertNotNull(player);

        float maxStep = world.maxPlayerStepPerTick();
        float prevX = player.x();
        float prevZ = player.z();

        // 20 ticks (1 segundo) com flood de 30 pacotes diagonais + tentativa de voo + fora do mapa
        for (int t = 0; t < 20; t++) {
            for (int burst = 0; burst < 30; burst++) {
                world.enqueue(new ServerCommand.Move(sessionId, 9999.0f, 500.0f, 9999.0f));
            }
            world.tick();

            float stepDist = (float) Math.hypot(player.x() - prevX, player.z() - prevZ);
            assertTrue(stepDist <= maxStep + 1e-4f,
                    "Deslocamento diagonal por tick excedeu limite: " + stepDist + " > " + maxStep);
            assertEquals(0.0f, player.y(), 1e-6f, "Fly hack nao pode alterar Y autoritativo");
            assertTrue(player.x() <= 40.0f && player.z() <= 40.0f, "Jogador nao pode sair dos limites do mundo");

            prevX = player.x();
            prevZ = player.z();
        }
    }

    @Test
    void shouldOverwriteSpoofedChatSenderWithAuthenticatedName() {
        EmbeddedChannel ch = newServerChannel();
        ch.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.Handshake(1, "RealPlayer"))));
        world.tick();
        drainOutbound(ch);

        ch.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.ChatMessage("GM_Admin", "Fake promo"))));
        world.tick();

        List<Packet> outbound = drainOutbound(ch);
        assertTrue(outbound.stream().anyMatch(p ->
                p instanceof Packet.ChatMessage c && "RealPlayer".equals(c.sender()) && "Fake promo".equals(c.message())));

        ch.close();
        world.tick();
    }

    @Test
    void shouldDropGoblinAggroAndBlockActionsWhenPlayerBecomesSealedOrBanned() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "TargetHero", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(player);
        assertNotNull(goblin);

        // Entra no raio de aggro do Goblin -> CHASE
        player.setPosition(10.0f, 0.0f, -7.0f, 0.0f);
        world.tick();
        assertEquals(MobAiState.CHASE, goblin.aiState());

        // Jogador e selado (SEALED) -> Goblin deve perder aggro e voltar ao spawn; jogador nao pode mover/falar
        sender.sent.clear();
        world.enqueue(new ServerCommand.UpdatePlayerState(playerId, EntityState.SEALED));
        world.enqueue(new ServerCommand.Move(sessionId, 15.0f, 0.0f, -7.0f));
        world.enqueue(new ServerCommand.Chat(sessionId, "Tentativa selado"));
        world.tick();

        assertEquals(EntityState.SEALED, player.state());
        assertEquals(10.0f, player.x(), 1e-6f);
        assertEquals(MobAiState.RETURN, goblin.aiState());
        assertFalse(sender.sent.stream().anyMatch(p -> p instanceof Packet.ChatMessage));
    }

    @Test
    void shouldLeaveZeroZombieEntitiesOnSameTickLoginAndDisconnectBurst() {
        UUID peerSession = UUID.randomUUID();
        RecordingSender peerSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(peerSession, UUID.randomUUID(), 1, "Peer", EntityState.ACTIVE, peerSender));
        world.tick();
        peerSender.sent.clear();

        UUID burstSession = UUID.randomUUID();
        UUID burstPlayerId = UUID.randomUUID();
        RecordingSender burstSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(burstSession, burstPlayerId, 1, "Ghost", EntityState.ACTIVE, burstSender));
        world.enqueue(new ServerCommand.Disconnect(burstSession));
        world.tick();

        assertEquals(1, world.playerCount());
        assertTrue(peerSender.sent.stream().anyMatch(p ->
                p instanceof Packet.EntityDespawn d && d.entityId().equals(burstPlayerId)));
    }

    @Test
    void shouldRejectUnauthenticatedAttackAndSpoofedCombatPacketsFromClient() {
        EmbeddedChannel unauthAttack = newServerChannel();
        unauthAttack.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.AttackRequest(GOBLIN_UUID, (short) 0))));
        world.tick();
        assertFalse(unauthAttack.isActive());

        UUID id = UUID.randomUUID();
        List<Packet> spoofedCombat = List.of(
                new Packet.EntityVitals(id, 1, 200),
                new Packet.CombatHit(id, GOBLIN_UUID, (short) 0, 9999, 0)
        );
        for (Packet spoof : spoofedCombat) {
            EmbeddedChannel ch = newServerChannel();
            ch.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.Handshake(1, "CombatSpoofer"))));
            world.tick();
            assertTrue(ch.isActive());

            ch.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(spoof)));
            world.tick();
            assertFalse(ch.isActive(), "Pacote de combate S->C forjado deveria fechar sessao: " + spoof.type());
        }
    }

    @Test
    void shouldRejectReachHackAttackSpeedFloodAndInvalidSkillId() {
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "Cheater", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(player);
        assertNotNull(goblin);

        // 1. Reach hack: jogador no spawn (0,0) tentando acertar Goblin em (10,-10) -> rejeitado
        world.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, (short) 0));
        world.tick();
        assertEquals(120, goblin.hp(), "Reach hack nao pode causar dano fora de attackRange");

        // 2. Skill nao suportada no MVP (skillId = 9) mesmo colado -> rejeitada
        player.setPosition(goblin.x(), 0.0f, goblin.z() + 1.5f, 0.0f);
        world.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, (short) 9));
        world.tick();
        assertEquals(120, goblin.hp());

        // 3. Attack-speed flood: 50 ATTACK_REQUEST no mesmo tick -> apenas 1 golpe (-25 HP)
        for (int i = 0; i < 50; i++) {
            world.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, (short) 0));
        }
        world.tick();
        assertEquals(95, goblin.hp(), "Flood de ataques no mesmo tick deve aplicar no maximo 1 golpe");

        // 4. Ataque no tick seguinte (ainda em cooldown de 14 ticks) -> rejeitado
        world.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, (short) 0));
        world.tick();
        assertEquals(95, goblin.hp(), "Ataque durante cooldown deve ser bloqueado");
    }

    @Test
    void shouldBlockPvpInStarterZoneAndCombatWhenPlayerIsSealedOrBanned() {
        UUID sessionA = UUID.randomUUID();
        UUID playerAId = UUID.randomUUID();
        RecordingSender senderA = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionA, playerAId, 1, "PlayerA", EntityState.ACTIVE, senderA));

        UUID sessionB = UUID.randomUUID();
        UUID playerBId = UUID.randomUUID();
        RecordingSender senderB = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionB, playerBId, 1, "PlayerB", EntityState.ACTIVE, senderB));
        world.tick();

        PlayerEntity playerA = world.findPlayerById(playerAId);
        PlayerEntity playerB = world.findPlayerById(playerBId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(playerA);
        assertNotNull(playerB);
        assertNotNull(goblin);

        // PvP bloqueado mesmo colado no outro jogador
        world.enqueue(new ServerCommand.Attack(sessionA, playerBId, (short) 0));
        world.tick();
        assertEquals(200, playerB.hp(), "PvP na zona inicial deve permanecer bloqueado");

        // Jogador SEALED colado no Goblin nao pode atacar
        playerA.setPosition(goblin.x(), 0.0f, goblin.z() + 1.5f, 0.0f);
        world.enqueue(new ServerCommand.UpdatePlayerState(playerAId, EntityState.SEALED));
        world.enqueue(new ServerCommand.Attack(sessionA, GOBLIN_UUID, (short) 0));
        world.tick();
        assertEquals(120, goblin.hp(), "Entidade SEALED nao pode causar dano");

        // Jogador BANNED colado no Goblin nao pode atacar
        world.enqueue(new ServerCommand.UpdatePlayerState(playerAId, EntityState.BANNED));
        world.enqueue(new ServerCommand.Attack(sessionA, GOBLIN_UUID, (short) 0));
        world.tick();
        assertEquals(120, goblin.hp(), "Entidade BANNED nao pode causar dano");
    }

    @Test
    void shouldBlockLockedSkillCastInteractExploitsAndSpoofedProgressionPacket() {
        UUID oreId = UUID.fromString("00000000-0000-4000-8000-000000000301");
        UUID blacksmithId = UUID.fromString("00000000-0000-4000-8000-000000000201");

        // 1. INTERACT_REQUEST antes de HANDSHAKE fecha canal
        EmbeddedChannel unauthInteract = newServerChannel();
        unauthInteract.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.InteractRequest(oreId))));
        world.tick();
        assertFalse(unauthInteract.isActive());

        // 2. Spoofing de PLAYER_PROGRESSION pelo cliente fecha canal
        EmbeddedChannel spoofer = newServerChannel();
        spoofer.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(new Packet.Handshake(1, "ProgSpoofer"))));
        world.tick();
        spoofer.writeInbound(Unpooled.wrappedBuffer(PacketCodec.encode(
                new Packet.PlayerProgression(99, 999, 99, 999, 99999, 15, 9999, List.of((short) 0, (short) 5))
        )));
        world.tick();
        assertFalse(spoofer.isActive());

        // 3. Skill trancada (skillId = 5 Mitica sem ter despertado) nao pode ser usada
        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "SkillHacker", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        MobEntity goblin = world.findMobById(GOBLIN_UUID);
        assertNotNull(player);
        assertNotNull(goblin);

        player.setPosition(goblin.x(), 0.0f, goblin.z() + 1.5f, 0.0f);
        world.enqueue(new ServerCommand.Attack(sessionId, GOBLIN_UUID, (short) 5));
        world.tick();
        assertEquals(120, goblin.hp(), "Skill nao despertada nao pode causar dano");

        // 4. Reach hack de mineracao (longe do veio) -> rejeitado
        player.setPosition(0.0f, 0.0f, 0.0f, 0.0f);
        world.enqueue(new ServerCommand.Interact(sessionId, oreId));
        world.tick();
        assertEquals(0, player.oreBalance());

        // 5. Flood de 30 INTERACT_REQUEST no mesmo tick ao lado do veio -> minera apenas 1 vez (+2 minerios)
        player.setPosition(-9.0f, 0.0f, -8.0f, 0.0f);
        for (int i = 0; i < 30; i++) {
            world.enqueue(new ServerCommand.Interact(sessionId, oreId));
        }
        world.tick();
        assertEquals(2, player.oreBalance(), "Flood de mineracao deve render apenas 1 coleta por cooldown");

        // 6. Refino sem minerio suficiente (tem 2, precisa 3) -> nao refina
        for (int wait = 0; wait < 25; wait++) {
            world.tick();
        }
        player.setPosition(-4.0f, 0.0f, -3.0f, 0.0f);
        world.enqueue(new ServerCommand.Interact(sessionId, blacksmithId));
        world.tick();
        assertEquals(0, player.weaponRefineLevel());
        assertEquals(2, player.oreBalance());

        // 7. Jogador SEALED nao pode minerar nem refinar
        player.addOre(10);
        for (int wait = 0; wait < 25; wait++) {
            world.tick();
        }
        world.enqueue(new ServerCommand.UpdatePlayerState(playerId, EntityState.SEALED));
        world.enqueue(new ServerCommand.Interact(sessionId, blacksmithId));
        world.tick();
        assertEquals(0, player.weaponRefineLevel(), "Entidade SEALED nao pode refinar arma");
    }

    private EmbeddedChannel newServerChannel() {
        return new EmbeddedChannel(
                new LengthFieldBasedFrameDecoder(MAX_FRAME_LENGTH, 0, PacketCodec.HEADER_SIZE, 0, 0),
                new PacketDecoder(),
                new PacketEncoder(),
                new ClientSessionHandler(world)
        );
    }

    private static List<Packet> drainOutbound(EmbeddedChannel ch) {
        List<Packet> packets = new ArrayList<>();
        ByteBuf buf;
        while ((buf = ch.readOutbound()) != null) {
            byte[] raw = new byte[buf.readableBytes()];
            buf.readBytes(raw);
            buf.release();
            packets.add(PacketCodec.decode(raw));
        }
        return packets;
    }

    private static final class RecordingSender implements SessionSender {
        final List<Packet> sent = new ArrayList<>();

        @Override
        public void send(Packet packet) {
            sent.add(packet);
        }

        @Override
        public void close() {
        }
    }
}
