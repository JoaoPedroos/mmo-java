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
