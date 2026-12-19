package com.mmo.shared.protocol;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PacketCodecTest {

    @Test
    void shouldEncodeAndDecodeHandshake() {
        Packet.Handshake original = new Packet.Handshake(1, "ClienteAlpha");
        byte[] bytes = PacketCodec.encode(original);
        Packet decoded = PacketCodec.decode(bytes);
        assertEquals(original, decoded);
    }

    @Test
    void shouldEncodeAndDecodeMoveRequest() {
        Packet.MoveRequest original = new Packet.MoveRequest(120.5f, 0.0f, -45.25f);
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
    }

    @Test
    void shouldEncodeAndDecodeEntityPositionWithUuid() {
        UUID entityId = UUID.randomUUID();
        Packet.EntityPosition original = new Packet.EntityPosition(entityId, 10.0f, 2.5f, 33.1f, 1.57f);
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
    }

    @Test
    void shouldEncodeAndDecodeUtf8ChatMessage() {
        Packet.ChatMessage original = new Packet.ChatMessage("João", "Bora fazer raid em Gludio!");
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
    }

    @Test
    void shouldEncodeAndDecodeLoginSuccessAndTickBoundaries() {
        UUID playerId = UUID.randomUUID();

        Packet.LoginSuccess regular = new Packet.LoginSuccess(playerId, 0.0f, 1.0f, 0.0f, 0.0f, 1200L);
        assertEquals(regular, PacketCodec.decode(PacketCodec.encode(regular)));

        Packet.LoginSuccess zeroTick = new Packet.LoginSuccess(playerId, -50.5f, 0.0f, 75.25f, 3.14f, 0L);
        assertEquals(zeroTick, PacketCodec.decode(PacketCodec.encode(zeroTick)));

        Packet.LoginSuccess maxTick = new Packet.LoginSuccess(playerId, 1.0f, 2.0f, 3.0f, 4.0f, Long.MAX_VALUE);
        assertEquals(maxTick, PacketCodec.decode(PacketCodec.encode(maxTick)));
    }

    @Test
    void shouldEncodeAndDecodeEntitySpawnGoblinMonster() {
        UUID goblinId = UUID.randomUUID();
        Packet.EntitySpawn original = new Packet.EntitySpawn(
                goblinId,
                EntityType.MONSTER,
                "Goblin",
                15.0f,
                0.0f,
                -20.0f,
                3.14f,
                EntityState.ACTIVE
        );
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
    }

    @Test
    void shouldEncodeAndDecodeEntityDespawn() {
        UUID entityId = UUID.randomUUID();
        Packet.EntityDespawn original = new Packet.EntityDespawn(entityId);
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
    }

    @Test
    void shouldPreserveUuidBitIntegrityAcrossAllUuidPackets() {
        List<UUID> testUuids = List.of(
                new UUID(0L, 0L),
                new UUID(-1L, -1L),
                new UUID(0x123456789ABCDEF0L, 0x0FEDCBA987654321L),
                UUID.randomUUID()
        );

        for (UUID uuid : testUuids) {
            Packet.EntityPosition pos = new Packet.EntityPosition(uuid, 1.0f, 2.0f, 3.0f, 0.5f);
            Packet.EntityPosition decodedPos = (Packet.EntityPosition) PacketCodec.decode(PacketCodec.encode(pos));
            assertEquals(uuid, decodedPos.entityId());

            Packet.LoginSuccess login = new Packet.LoginSuccess(uuid, 10.0f, 20.0f, 30.0f, 1.57f, 42L);
            Packet.LoginSuccess decodedLogin = (Packet.LoginSuccess) PacketCodec.decode(PacketCodec.encode(login));
            assertEquals(uuid, decodedLogin.playerEntityId());

            Packet.EntitySpawn spawn = new Packet.EntitySpawn(uuid, EntityType.PLAYER, "Hero", 0f, 0f, 0f, 0f, EntityState.ACTIVE);
            Packet.EntitySpawn decodedSpawn = (Packet.EntitySpawn) PacketCodec.decode(PacketCodec.encode(spawn));
            assertEquals(uuid, decodedSpawn.entityId());

            Packet.EntityDespawn despawn = new Packet.EntityDespawn(uuid);
            Packet.EntityDespawn decodedDespawn = (Packet.EntityDespawn) PacketCodec.decode(PacketCodec.encode(despawn));
            assertEquals(uuid, decodedDespawn.entityId());
        }
    }

    @Test
    void shouldEncodeExactBigEndianBinaryLayoutForSprint3Packets() {
        UUID uuid = new UUID(0x0102030405060708L, 0x1112131415161718L);

        // ENTITY_POSITION: [4B len=33][1B opcode=0x03][16B uuid][16B floats]
        byte[] posFrame = PacketCodec.encode(new Packet.EntityPosition(uuid, 1.5f, -2.5f, 3.25f, 0.75f));
        assertEquals(4 + 33, posFrame.length);
        ByteBuffer posBuf = ByteBuffer.wrap(posFrame);
        assertEquals(33, posBuf.getInt());
        assertEquals((byte) 0x03, posBuf.get());
        assertEquals(uuid.getMostSignificantBits(), posBuf.getLong());
        assertEquals(uuid.getLeastSignificantBits(), posBuf.getLong());
        assertEquals(1.5f, posBuf.getFloat());
        assertEquals(-2.5f, posBuf.getFloat());
        assertEquals(3.25f, posBuf.getFloat());
        assertEquals(0.75f, posBuf.getFloat());

        // LOGIN_SUCCESS: [4B len=41][1B opcode=0x05][16B uuid][16B floats][8B serverTick]
        byte[] loginFrame = PacketCodec.encode(new Packet.LoginSuccess(uuid, 10f, 20f, 30f, 1.25f, 999L));
        assertEquals(4 + 41, loginFrame.length);
        ByteBuffer loginBuf = ByteBuffer.wrap(loginFrame);
        assertEquals(41, loginBuf.getInt());
        assertEquals((byte) 0x05, loginBuf.get());
        assertEquals(uuid.getMostSignificantBits(), loginBuf.getLong());
        assertEquals(uuid.getLeastSignificantBits(), loginBuf.getLong());
        assertEquals(10f, loginBuf.getFloat());
        assertEquals(20f, loginBuf.getFloat());
        assertEquals(30f, loginBuf.getFloat());
        assertEquals(1.25f, loginBuf.getFloat());
        assertEquals(999L, loginBuf.getLong());

        // ENTITY_SPAWN: [4B len=37+nameLen][1B opcode=0x10][16B uuid][1B type][2B nameLen][name][16B floats][1B state]
        byte[] nameBytes = "Goblin".getBytes(StandardCharsets.UTF_8);
        byte[] spawnFrame = PacketCodec.encode(
                new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 4f, 5f, 6f, 2.5f, EntityState.SEALED)
        );
        assertEquals(4 + 37 + nameBytes.length, spawnFrame.length);
        ByteBuffer spawnBuf = ByteBuffer.wrap(spawnFrame);
        assertEquals(37 + nameBytes.length, spawnBuf.getInt());
        assertEquals((byte) 0x10, spawnBuf.get());
        assertEquals(uuid.getMostSignificantBits(), spawnBuf.getLong());
        assertEquals(uuid.getLeastSignificantBits(), spawnBuf.getLong());
        assertEquals(EntityType.MONSTER.id(), spawnBuf.get());
        assertEquals(nameBytes.length, Short.toUnsignedInt(spawnBuf.getShort()));
        byte[] readName = new byte[nameBytes.length];
        spawnBuf.get(readName);
        assertEquals("Goblin", new String(readName, StandardCharsets.UTF_8));
        assertEquals(4f, spawnBuf.getFloat());
        assertEquals(5f, spawnBuf.getFloat());
        assertEquals(6f, spawnBuf.getFloat());
        assertEquals(2.5f, spawnBuf.getFloat());
        assertEquals(EntityState.SEALED.id(), spawnBuf.get());

        // ENTITY_DESPAWN: [4B len=17][1B opcode=0x11][16B uuid]
        byte[] despawnFrame = PacketCodec.encode(new Packet.EntityDespawn(uuid));
        assertEquals(4 + 17, despawnFrame.length);
        ByteBuffer despawnBuf = ByteBuffer.wrap(despawnFrame);
        assertEquals(17, despawnBuf.getInt());
        assertEquals((byte) 0x11, despawnBuf.get());
        assertEquals(uuid.getMostSignificantBits(), despawnBuf.getLong());
        assertEquals(uuid.getLeastSignificantBits(), despawnBuf.getLong());
    }

    @Test
    void shouldEncodeAndDecodeEntitySpawnWithAllEntityTypesAndStates() {
        UUID playerUuid = UUID.randomUUID();
        Packet.EntitySpawn sealedPlayer = new Packet.EntitySpawn(
                playerUuid,
                EntityType.PLAYER,
                "Guerreiro Ômega",
                100.0f,
                50.0f,
                -10.0f,
                1.57f,
                EntityState.SEALED
        );
        assertEquals(sealedPlayer, PacketCodec.decode(PacketCodec.encode(sealedPlayer)));

        UUID npcUuid = UUID.randomUUID();
        Packet.EntitySpawn activeNpc = new Packet.EntitySpawn(
                npcUuid,
                EntityType.NPC,
                "Blacksmith",
                0.0f,
                0.0f,
                0.0f,
                0.0f,
                EntityState.ACTIVE
        );
        assertEquals(activeNpc, PacketCodec.decode(PacketCodec.encode(activeNpc)));

        UUID bannedMobUuid = UUID.randomUUID();
        Packet.EntitySpawn bannedMob = new Packet.EntitySpawn(
                bannedMobUuid,
                EntityType.MONSTER,
                "BossBanned",
                5.0f,
                10.0f,
                15.0f,
                3.14f,
                EntityState.BANNED
        );
        assertEquals(bannedMob, PacketCodec.decode(PacketCodec.encode(bannedMob)));
    }

    @Test
    void shouldAcceptExactUtf8ByteLimitsAndRejectOverflow() {
        UUID id = UUID.randomUUID();
        String exactAsciiName = "A".repeat(Packet.MAX_NAME_BYTES); // 32 bytes
        String exactUtf8Name = "é".repeat(Packet.MAX_NAME_BYTES / 2); // 16 chars = 32 UTF-8 bytes
        String overflowAsciiName = "A".repeat(Packet.MAX_NAME_BYTES + 1); // 33 bytes
        String overflowUtf8Name = "é".repeat((Packet.MAX_NAME_BYTES / 2) + 1); // 17 chars = 34 UTF-8 bytes

        String exactAsciiMsg = "M".repeat(Packet.MAX_MESSAGE_BYTES); // 256 bytes
        String exactUtf8Msg = "é".repeat(Packet.MAX_MESSAGE_BYTES / 2); // 128 chars = 256 UTF-8 bytes
        String overflowAsciiMsg = "M".repeat(Packet.MAX_MESSAGE_BYTES + 1); // 257 bytes
        String overflowUtf8Msg = "é".repeat((Packet.MAX_MESSAGE_BYTES / 2) + 1); // 129 chars = 258 UTF-8 bytes

        // Exact limits succeed and round-trip
        Packet.Handshake hsAscii = new Packet.Handshake(1, exactAsciiName);
        assertEquals(hsAscii, PacketCodec.decode(PacketCodec.encode(hsAscii)));
        Packet.Handshake hsUtf8 = new Packet.Handshake(1, exactUtf8Name);
        assertEquals(hsUtf8, PacketCodec.decode(PacketCodec.encode(hsUtf8)));

        Packet.ChatMessage chatAscii = new Packet.ChatMessage(exactAsciiName, exactAsciiMsg);
        assertEquals(chatAscii, PacketCodec.decode(PacketCodec.encode(chatAscii)));
        Packet.ChatMessage chatUtf8 = new Packet.ChatMessage(exactUtf8Name, exactUtf8Msg);
        assertEquals(chatUtf8, PacketCodec.decode(PacketCodec.encode(chatUtf8)));

        Packet.EntitySpawn spawnAscii = new Packet.EntitySpawn(id, EntityType.MONSTER, exactAsciiName, 0f, 0f, 0f, 0f, EntityState.ACTIVE);
        assertEquals(spawnAscii, PacketCodec.decode(PacketCodec.encode(spawnAscii)));
        Packet.EntitySpawn spawnUtf8 = new Packet.EntitySpawn(id, EntityType.MONSTER, exactUtf8Name, 0f, 0f, 0f, 0f, EntityState.ACTIVE);
        assertEquals(spawnUtf8, PacketCodec.decode(PacketCodec.encode(spawnUtf8)));

        // Exceeding byte limits fails (both ASCII and multi-byte UTF-8)
        assertThrows(ProtocolException.class, () -> new Packet.Handshake(1, overflowAsciiName));
        assertThrows(ProtocolException.class, () -> new Packet.Handshake(1, overflowUtf8Name));

        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage(overflowAsciiName, "oi"));
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage(overflowUtf8Name, "oi"));
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage("Player", overflowAsciiMsg));
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage("Player", overflowUtf8Msg));

        assertThrows(ProtocolException.class, () ->
                new Packet.EntitySpawn(id, EntityType.MONSTER, overflowAsciiName, 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () ->
                new Packet.EntitySpawn(id, EntityType.MONSTER, overflowUtf8Name, 0f, 0f, 0f, 0f, EntityState.ACTIVE));
    }

    @Test
    void shouldVerifyAllPacketTypeAndOpcodeMappings() {
        UUID uuid = UUID.randomUUID();
        UUID targetUuid = UUID.randomUUID();

        assertEquals(12, PacketType.values().length);
        for (PacketType type : PacketType.values()) {
            assertEquals(type, PacketType.fromOpcode(type.opcode()));
        }

        assertEquals(PacketType.HANDSHAKE, new Packet.Handshake(1, "Client").type());
        assertEquals((byte) 0x01, PacketType.HANDSHAKE.opcode());

        assertEquals(PacketType.MOVE_REQUEST, new Packet.MoveRequest(0f, 0f, 0f).type());
        assertEquals((byte) 0x02, PacketType.MOVE_REQUEST.opcode());

        assertEquals(PacketType.ENTITY_POSITION, new Packet.EntityPosition(uuid, 0f, 0f, 0f, 0f).type());
        assertEquals((byte) 0x03, PacketType.ENTITY_POSITION.opcode());

        assertEquals(PacketType.CHAT_MESSAGE, new Packet.ChatMessage("User", "Hello").type());
        assertEquals((byte) 0x04, PacketType.CHAT_MESSAGE.opcode());

        assertEquals(PacketType.LOGIN_SUCCESS, new Packet.LoginSuccess(uuid, 0f, 0f, 0f, 0f, 10L).type());
        assertEquals((byte) 0x05, PacketType.LOGIN_SUCCESS.opcode());

        assertEquals(PacketType.ENTITY_SPAWN, new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, 0f, 0f, 0f, EntityState.ACTIVE).type());
        assertEquals((byte) 0x10, PacketType.ENTITY_SPAWN.opcode());

        assertEquals(PacketType.ENTITY_DESPAWN, new Packet.EntityDespawn(uuid).type());
        assertEquals((byte) 0x11, PacketType.ENTITY_DESPAWN.opcode());

        assertEquals(PacketType.ATTACK_REQUEST, new Packet.AttackRequest(targetUuid, (short) 0).type());
        assertEquals((byte) 0x20, PacketType.ATTACK_REQUEST.opcode());

        assertEquals(PacketType.ENTITY_VITALS, new Packet.EntityVitals(uuid, 100, 120).type());
        assertEquals((byte) 0x21, PacketType.ENTITY_VITALS.opcode());

        assertEquals(PacketType.COMBAT_HIT, new Packet.CombatHit(uuid, targetUuid, (short) 0, 25, 95).type());
        assertEquals((byte) 0x22, PacketType.COMBAT_HIT.opcode());

        assertEquals(PacketType.INTERACT_REQUEST, new Packet.InteractRequest(targetUuid).type());
        assertEquals((byte) 0x23, PacketType.INTERACT_REQUEST.opcode());

        assertEquals(PacketType.PLAYER_PROGRESSION, new Packet.PlayerProgression(1, 0, 1, 0, 0, 0, 25, List.of((short) 0)).type());
        assertEquals((byte) 0x24, PacketType.PLAYER_PROGRESSION.opcode());
    }

    @ParameterizedTest
    @ValueSource(floats = {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY})
    void shouldRejectNonFiniteFloatsInAllPacketConstructors(float invalid) {
        UUID uuid = UUID.randomUUID();

        // MoveRequest
        assertThrows(ProtocolException.class, () -> new Packet.MoveRequest(invalid, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.MoveRequest(0f, invalid, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.MoveRequest(0f, 0f, invalid));

        // EntityPosition
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(uuid, invalid, 0f, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(uuid, 0f, invalid, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(uuid, 0f, 0f, invalid, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(uuid, 0f, 0f, 0f, invalid));

        // LoginSuccess
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, invalid, 0f, 0f, 0f, 1L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, 0f, invalid, 0f, 0f, 1L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, 0f, 0f, invalid, 0f, 1L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, 0f, 0f, 0f, invalid, 1L));

        // EntitySpawn
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", invalid, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, invalid, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, 0f, invalid, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, 0f, 0f, invalid, EntityState.ACTIVE));
    }

    @ParameterizedTest
    @ValueSource(floats = {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY})
    void shouldRejectNonFiniteFloatsWhenDecodingRawFrames(float invalid) {
        // Forged MOVE_REQUEST
        byte[] moveFrame = ByteBuffer.allocate(4 + 1 + 12)
                .putInt(1 + 12)
                .put(PacketType.MOVE_REQUEST.opcode())
                .putFloat(invalid).putFloat(0f).putFloat(0f)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(moveFrame));

        // Forged ENTITY_POSITION
        byte[] posFrame = ByteBuffer.allocate(4 + 1 + 16 + 16)
                .putInt(1 + 16 + 16)
                .put(PacketType.ENTITY_POSITION.opcode())
                .putLong(1L).putLong(2L)
                .putFloat(0f).putFloat(invalid).putFloat(0f).putFloat(0f)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(posFrame));

        // Forged LOGIN_SUCCESS
        byte[] loginFrame = ByteBuffer.allocate(4 + 1 + 16 + 16 + 8)
                .putInt(1 + 16 + 16 + 8)
                .put(PacketType.LOGIN_SUCCESS.opcode())
                .putLong(1L).putLong(2L)
                .putFloat(0f).putFloat(0f).putFloat(invalid).putFloat(0f)
                .putLong(10L)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(loginFrame));

        // Forged ENTITY_SPAWN
        byte[] nameBytes = "Goblin".getBytes(StandardCharsets.UTF_8);
        int spawnBody = 1 + 16 + 1 + 2 + nameBytes.length + 16 + 1;
        byte[] spawnFrame = ByteBuffer.allocate(4 + spawnBody)
                .putInt(spawnBody)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put(EntityType.MONSTER.id())
                .putShort((short) nameBytes.length)
                .put(nameBytes)
                .putFloat(0f).putFloat(0f).putFloat(0f).putFloat(invalid)
                .put(EntityState.ACTIVE.id())
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(spawnFrame));
    }

    @Test
    void shouldRejectNullBlankAndInvalidDomainFieldsInConstructors() {
        UUID uuid = UUID.randomUUID();

        // Handshake
        assertThrows(ProtocolException.class, () -> new Packet.Handshake(0, "Client"));
        assertThrows(ProtocolException.class, () -> new Packet.Handshake(-1, "Client"));
        assertThrows(ProtocolException.class, () -> new Packet.Handshake(Integer.MIN_VALUE, "Client"));
        assertThrows(ProtocolException.class, () -> new Packet.Handshake(1, null));
        assertThrows(ProtocolException.class, () -> new Packet.Handshake(1, ""));
        assertThrows(ProtocolException.class, () -> new Packet.Handshake(1, "   "));

        // ChatMessage
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage(null, "Hello"));
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage("", "Hello"));
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage("   ", "Hello"));
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage("User", null));
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage("User", ""));
        assertThrows(ProtocolException.class, () -> new Packet.ChatMessage("User", "   "));

        // EntityPosition
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(null, 0f, 0f, 0f, 0f));

        // LoginSuccess
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(null, 0f, 0f, 0f, 0f, 0L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, 0f, 0f, 0f, 0f, -1L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, 0f, 0f, 0f, 0f, Long.MIN_VALUE));

        // EntitySpawn
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(null, EntityType.MONSTER, "Goblin", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, null, "Goblin", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, null, 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "   ", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, 0f, 0f, 0f, null));

        // EntityDespawn
        assertThrows(ProtocolException.class, () -> new Packet.EntityDespawn(null));
    }

    @Test
    void shouldRejectInvalidDomainValuesWhenDecodingRawFrames() {
        // Forged HANDSHAKE with protocolVersion <= 0
        byte[] nameBytes = "Client".getBytes(StandardCharsets.UTF_8);
        int hsBody = 1 + 4 + 2 + nameBytes.length;
        byte[] badVersionHandshake = ByteBuffer.allocate(4 + hsBody)
                .putInt(hsBody)
                .put(PacketType.HANDSHAKE.opcode())
                .putInt(0)
                .putShort((short) nameBytes.length)
                .put(nameBytes)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(badVersionHandshake));

        // Forged LOGIN_SUCCESS with negative serverTick
        byte[] negativeTickLogin = ByteBuffer.allocate(4 + 41)
                .putInt(41)
                .put(PacketType.LOGIN_SUCCESS.opcode())
                .putLong(1L).putLong(2L)
                .putFloat(0f).putFloat(0f).putFloat(0f).putFloat(0f)
                .putLong(-1L)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(negativeTickLogin));

        // Forged ENTITY_SPAWN with invalid EntityType byte
        byte[] goblinBytes = "Goblin".getBytes(StandardCharsets.UTF_8);
        int spawnBody = 1 + 16 + 1 + 2 + goblinBytes.length + 16 + 1;
        byte[] badTypeSpawn = ByteBuffer.allocate(4 + spawnBody)
                .putInt(spawnBody)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put((byte) 0x99)
                .putShort((short) goblinBytes.length)
                .put(goblinBytes)
                .putFloat(0f).putFloat(0f).putFloat(0f).putFloat(0f)
                .put(EntityState.ACTIVE.id())
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(badTypeSpawn));

        // Forged ENTITY_SPAWN with invalid EntityState byte
        byte[] badStateSpawn = ByteBuffer.allocate(4 + spawnBody)
                .putInt(spawnBody)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put(EntityType.MONSTER.id())
                .putShort((short) goblinBytes.length)
                .put(goblinBytes)
                .putFloat(0f).putFloat(0f).putFloat(0f).putFloat(0f)
                .put((byte) 0x00)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(badStateSpawn));

        // Forged ENTITY_SPAWN with blank name on wire
        byte[] blankBytes = "   ".getBytes(StandardCharsets.UTF_8);
        int blankSpawnBody = 1 + 16 + 1 + 2 + blankBytes.length + 16 + 1;
        byte[] blankNameSpawn = ByteBuffer.allocate(4 + blankSpawnBody)
                .putInt(blankSpawnBody)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put(EntityType.MONSTER.id())
                .putShort((short) blankBytes.length)
                .put(blankBytes)
                .putFloat(0f).putFloat(0f).putFloat(0f).putFloat(0f)
                .put(EntityState.ACTIVE.id())
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(blankNameSpawn));

        // Forged ENTITY_SPAWN with zero-length name on wire
        int zeroNameSpawnBody = 1 + 16 + 1 + 2 + 16 + 1;
        byte[] zeroNameSpawn = ByteBuffer.allocate(4 + zeroNameSpawnBody)
                .putInt(zeroNameSpawnBody)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put(EntityType.MONSTER.id())
                .putShort((short) 0)
                .putFloat(0f).putFloat(0f).putFloat(0f).putFloat(0f)
                .put(EntityState.ACTIVE.id())
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(zeroNameSpawn));

        // Forged ENTITY_SPAWN with oversized name length (> 32 bytes) on wire
        byte[] oversizedName = "A".repeat(Packet.MAX_NAME_BYTES + 1).getBytes(StandardCharsets.UTF_8);
        int oversizedSpawnBody = 1 + 16 + 1 + 2 + oversizedName.length + 16 + 1;
        byte[] oversizedNameSpawn = ByteBuffer.allocate(4 + oversizedSpawnBody)
                .putInt(oversizedSpawnBody)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put(EntityType.MONSTER.id())
                .putShort((short) oversizedName.length)
                .put(oversizedName)
                .putFloat(0f).putFloat(0f).putFloat(0f).putFloat(0f)
                .put(EntityState.ACTIVE.id())
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(oversizedNameSpawn));
    }

    @Test
    void shouldRejectNullAndMalformedFramesInCodec() {
        assertThrows(ProtocolException.class, () -> PacketCodec.encode(null));
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(null));
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(new byte[0]));
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(new byte[4])); // Menor que HEADER_SIZE + 1
    }

    @ParameterizedTest
    @ValueSource(bytes = {0x00, 0x06, 0x0F, 0x12, 0x7F, (byte) 0xFF})
    void shouldRejectUnknownOpcodes(byte invalidOpcode) {
        assertThrows(ProtocolException.class, () -> PacketType.fromOpcode(invalidOpcode));

        byte[] frame = ByteBuffer.allocate(5)
                .putInt(1)
                .put(invalidOpcode)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(frame));
    }

    @Test
    void shouldRejectInvalidBodyLengthDeclarations() {
        int[] invalidLengths = {0, -1, Integer.MIN_VALUE, PacketCodec.MAX_PACKET_SIZE + 1, Integer.MAX_VALUE};
        for (int invalidLength : invalidLengths) {
            byte[] frame = ByteBuffer.allocate(5)
                    .putInt(invalidLength)
                    .put(PacketType.HANDSHAKE.opcode())
                    .array();
            assertThrows(ProtocolException.class, () -> PacketCodec.decode(frame));
        }

        // Declared bodyLength does not match actual remaining bytes
        byte[] validDespawn = PacketCodec.encode(new Packet.EntityDespawn(UUID.randomUUID()));
        ByteBuffer shorterDeclaration = ByteBuffer.wrap(validDespawn.clone());
        shorterDeclaration.putInt(0, 16); // Actual remaining is 17
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(shorterDeclaration.array()));

        ByteBuffer longerDeclaration = ByteBuffer.wrap(validDespawn.clone());
        longerDeclaration.putInt(0, 18); // Actual remaining is 17
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(longerDeclaration.array()));
    }

    @Test
    void shouldRejectTruncatedPayloadsAcrossAllPackets() {
        // Truncated MOVE_REQUEST
        byte[] truncatedMove = ByteBuffer.allocate(4 + 5)
                .putInt(5)
                .put(PacketType.MOVE_REQUEST.opcode())
                .putFloat(10.0f) // Faltam targetY e targetZ
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedMove));

        // Truncated ENTITY_POSITION (falta yaw)
        byte[] truncatedPos = ByteBuffer.allocate(4 + 29)
                .putInt(29)
                .put(PacketType.ENTITY_POSITION.opcode())
                .putLong(1L).putLong(2L)
                .putFloat(1f).putFloat(2f).putFloat(3f)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedPos));

        // Truncated LOGIN_SUCCESS (precisa de 41 bytes de corpo: 1 opcode + 16 uuid + 16 floats + 8 tick)
        byte[] truncatedLogin = ByteBuffer.allocate(4 + 17)
                .putInt(17)
                .put(PacketType.LOGIN_SUCCESS.opcode())
                .putLong(1L).putLong(2L)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedLogin));

        // Truncated ENTITY_DESPAWN (precisa de 17 bytes de corpo: 1 opcode + 16 uuid)
        byte[] truncatedDespawn = ByteBuffer.allocate(4 + 9)
                .putInt(9)
                .put(PacketType.ENTITY_DESPAWN.opcode())
                .putLong(1L) // Apenas metade do UUID (8 bytes)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedDespawn));

        // Truncated ENTITY_SPAWN (corta antes das coordenadas e estado)
        byte[] nameBytes = "Goblin".getBytes(StandardCharsets.UTF_8);
        int incompleteBodySize = 1 + 16 + 1 + 2 + nameBytes.length;
        byte[] truncatedSpawn = ByteBuffer.allocate(4 + incompleteBodySize)
                .putInt(incompleteBodySize)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put(EntityType.MONSTER.id())
                .putShort((short) nameBytes.length)
                .put(nameBytes)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedSpawn));

        // Truncated ENTITY_SPAWN (falta apenas o byte final de EntityState)
        int missingStateBodySize = 1 + 16 + 1 + 2 + nameBytes.length + 16;
        byte[] missingStateSpawn = ByteBuffer.allocate(4 + missingStateBodySize)
                .putInt(missingStateBodySize)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put(EntityType.MONSTER.id())
                .putShort((short) nameBytes.length)
                .put(nameBytes)
                .putFloat(1f).putFloat(2f).putFloat(3f).putFloat(4f)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(missingStateSpawn));
    }

    @Test
    void shouldRejectTrailingBytesAcrossPackets() {
        UUID uuid = UUID.randomUUID();
        UUID targetUuid = UUID.randomUUID();
        List<Packet> packets = List.of(
                new Packet.MoveRequest(1f, 2f, 3f),
                new Packet.EntityPosition(uuid, 1f, 2f, 3f, 4f),
                new Packet.LoginSuccess(uuid, 1f, 2f, 3f, 4f, 100L),
                new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 1f, 2f, 3f, 4f, EntityState.ACTIVE),
                new Packet.EntityDespawn(uuid),
                new Packet.AttackRequest(targetUuid, (short) 0),
                new Packet.EntityVitals(uuid, 80, 120),
                new Packet.CombatHit(uuid, targetUuid, (short) 0, 20, 100)
        );

        for (Packet packet : packets) {
            byte[] valid = PacketCodec.encode(packet);
            ByteBuffer tampered = ByteBuffer.allocate(valid.length + 1);
            tampered.putInt(valid.length - PacketCodec.HEADER_SIZE + 1); // Declara 1 byte extra
            tampered.put(valid, PacketCodec.HEADER_SIZE, valid.length - PacketCodec.HEADER_SIZE);
            tampered.put((byte) 0x00); // Byte lixo
            assertThrows(ProtocolException.class, () -> PacketCodec.decode(tampered.array()));
        }
    }

    @Test
    void shouldEncodeAndDecodeSprint5CombatPacketsWithExactBigEndianLayout() {
        UUID attackerId = new UUID(0x1122334455667788L, 0x99AABBCCDDEEFF00L);
        UUID targetId = new UUID(0x0102030405060708L, 0x1020304050607080L);

        // ATTACK_REQUEST: [4B len=19][1B opcode=0x20][16B targetUuid][2B skillId]
        Packet.AttackRequest attack = new Packet.AttackRequest(targetId, (short) 0);
        byte[] attackFrame = PacketCodec.encode(attack);
        assertEquals(4 + 19, attackFrame.length);
        ByteBuffer attackBuf = ByteBuffer.wrap(attackFrame);
        assertEquals(19, attackBuf.getInt());
        assertEquals((byte) 0x20, attackBuf.get());
        assertEquals(targetId.getMostSignificantBits(), attackBuf.getLong());
        assertEquals(targetId.getLeastSignificantBits(), attackBuf.getLong());
        assertEquals((short) 0, attackBuf.getShort());
        assertEquals(attack, PacketCodec.decode(attackFrame));

        // ENTITY_VITALS: [4B len=25][1B opcode=0x21][16B entityId][4B currentHp][4B maxHp]
        Packet.EntityVitals vitals = new Packet.EntityVitals(targetId, 95, 120);
        byte[] vitalsFrame = PacketCodec.encode(vitals);
        assertEquals(4 + 25, vitalsFrame.length);
        ByteBuffer vitalsBuf = ByteBuffer.wrap(vitalsFrame);
        assertEquals(25, vitalsBuf.getInt());
        assertEquals((byte) 0x21, vitalsBuf.get());
        assertEquals(targetId.getMostSignificantBits(), vitalsBuf.getLong());
        assertEquals(targetId.getLeastSignificantBits(), vitalsBuf.getLong());
        assertEquals(95, vitalsBuf.getInt());
        assertEquals(120, vitalsBuf.getInt());
        assertEquals(vitals, PacketCodec.decode(vitalsFrame));

        // Zero HP and Full HP boundaries are valid
        Packet.EntityVitals deadVitals = new Packet.EntityVitals(targetId, 0, 120);
        assertEquals(deadVitals, PacketCodec.decode(PacketCodec.encode(deadVitals)));
        Packet.EntityVitals fullVitals = new Packet.EntityVitals(targetId, 120, 120);
        assertEquals(fullVitals, PacketCodec.decode(PacketCodec.encode(fullVitals)));

        // COMBAT_HIT: [4B len=43][1B opcode=0x22][16B attacker][16B target][2B skillId][4B dmg][4B remHp]
        Packet.CombatHit hit = new Packet.CombatHit(attackerId, targetId, (short) 1, 25, 95);
        byte[] hitFrame = PacketCodec.encode(hit);
        assertEquals(4 + 43, hitFrame.length);
        ByteBuffer hitBuf = ByteBuffer.wrap(hitFrame);
        assertEquals(43, hitBuf.getInt());
        assertEquals((byte) 0x22, hitBuf.get());
        assertEquals(attackerId.getMostSignificantBits(), hitBuf.getLong());
        assertEquals(attackerId.getLeastSignificantBits(), hitBuf.getLong());
        assertEquals(targetId.getMostSignificantBits(), hitBuf.getLong());
        assertEquals(targetId.getLeastSignificantBits(), hitBuf.getLong());
        assertEquals((short) 1, hitBuf.getShort());
        assertEquals(25, hitBuf.getInt());
        assertEquals(95, hitBuf.getInt());
        assertEquals(hit, PacketCodec.decode(hitFrame));
    }

    @Test
    void shouldRejectInvalidCombatPacketFieldsInConstructorsAndRawFrames() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        // Constructors
        assertThrows(ProtocolException.class, () -> new Packet.AttackRequest(null, (short) 0));
        assertThrows(ProtocolException.class, () -> new Packet.AttackRequest(b, (short) -1));

        assertThrows(ProtocolException.class, () -> new Packet.EntityVitals(null, 10, 100));
        assertThrows(ProtocolException.class, () -> new Packet.EntityVitals(a, 0, 0));
        assertThrows(ProtocolException.class, () -> new Packet.EntityVitals(a, 10, -50));
        assertThrows(ProtocolException.class, () -> new Packet.EntityVitals(a, -1, 100));
        assertThrows(ProtocolException.class, () -> new Packet.EntityVitals(a, 101, 100));

        assertThrows(ProtocolException.class, () -> new Packet.CombatHit(null, b, (short) 0, 10, 90));
        assertThrows(ProtocolException.class, () -> new Packet.CombatHit(a, null, (short) 0, 10, 90));
        assertThrows(ProtocolException.class, () -> new Packet.CombatHit(a, b, (short) -1, 10, 90));
        assertThrows(ProtocolException.class, () -> new Packet.CombatHit(a, b, (short) 0, -5, 90));
        assertThrows(ProtocolException.class, () -> new Packet.CombatHit(a, b, (short) 0, 10, -1));

        // Forged raw frames
        byte[] negSkillAttack = ByteBuffer.allocate(4 + 19)
                .putInt(19).put(PacketType.ATTACK_REQUEST.opcode())
                .putLong(1L).putLong(2L).putShort((short) -1)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(negSkillAttack));

        byte[] overMaxHpVitals = ByteBuffer.allocate(4 + 25)
                .putInt(25).put(PacketType.ENTITY_VITALS.opcode())
                .putLong(1L).putLong(2L).putInt(150).putInt(120)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(overMaxHpVitals));

        byte[] negDamageHit = ByteBuffer.allocate(4 + 43)
                .putInt(43).put(PacketType.COMBAT_HIT.opcode())
                .putLong(1L).putLong(2L).putLong(3L).putLong(4L)
                .putShort((short) 0).putInt(-10).putInt(50)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(negDamageHit));

        // Truncated frames
        byte[] truncatedAttack = ByteBuffer.allocate(4 + 17)
                .putInt(17).put(PacketType.ATTACK_REQUEST.opcode())
                .putLong(1L).putLong(2L) // falta skillId
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedAttack));

        byte[] truncatedVitals = ByteBuffer.allocate(4 + 21)
                .putInt(21).put(PacketType.ENTITY_VITALS.opcode())
                .putLong(1L).putLong(2L).putInt(100) // falta maxHp
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedVitals));

        byte[] truncatedHit = ByteBuffer.allocate(4 + 35)
                .putInt(35).put(PacketType.COMBAT_HIT.opcode())
                .putLong(1L).putLong(2L).putLong(3L).putLong(4L).putShort((short) 0) // faltam damage e remHp
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedHit));
    }

    @Test
    void shouldEncodeDecodeAndValidateSprint6InteractAndProgressionPackets() {
        UUID nodeId = UUID.randomUUID();
        Packet.InteractRequest interact = new Packet.InteractRequest(nodeId);
        byte[] interactFrame = PacketCodec.encode(interact);
        assertEquals(4 + 17, interactFrame.length);
        assertEquals(interact, PacketCodec.decode(interactFrame));

        Packet.PlayerProgression prog = new Packet.PlayerProgression(
                3, 5, 2, 8, 14, 2, 37, List.of((short) 0, (short) 3, (short) 5)
        );
        byte[] progFrame = PacketCodec.encode(prog);
        assertEquals(4 + 1 + 28 + 1 + 6, progFrame.length);
        assertEquals(prog, PacketCodec.decode(progFrame));

        // Rejeicoes de validacao
        assertThrows(ProtocolException.class, () -> new Packet.InteractRequest(null));
        assertThrows(ProtocolException.class, () -> new Packet.PlayerProgression(0, 0, 1, 0, 0, 0, 25, List.of((short) 0)));
        assertThrows(ProtocolException.class, () -> new Packet.PlayerProgression(1, -1, 1, 0, 0, 0, 25, List.of((short) 0)));
        assertThrows(ProtocolException.class, () -> new Packet.PlayerProgression(1, 0, 1, 0, -5, 0, 25, List.of((short) 0)));
        assertThrows(ProtocolException.class, () -> new Packet.PlayerProgression(1, 0, 1, 0, 0, 0, 0, List.of((short) 0)));
        assertThrows(ProtocolException.class, () -> new Packet.PlayerProgression(1, 0, 1, 0, 0, 0, 25, null));
        assertThrows(ProtocolException.class, () -> new Packet.PlayerProgression(1, 0, 1, 0, 0, 0, 25, List.of((short) -1)));

        // Frame forjado com skillCount acima do limite (33 > 32)
        byte[] tooManySkills = ByteBuffer.allocate(4 + 1 + 28 + 1)
                .putInt(30)
                .put(PacketType.PLAYER_PROGRESSION.opcode())
                .putInt(1).putInt(0).putInt(1).putInt(0).putInt(0).putInt(0).putInt(25)
                .put((byte) (Packet.MAX_UNLOCKED_SKILLS + 1))
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(tooManySkills));
    }
}
