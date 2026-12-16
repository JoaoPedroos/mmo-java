package com.mmo.shared.protocol;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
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
    void shouldEncodeAndDecodeLoginSuccess() {
        UUID playerId = UUID.randomUUID();
        Packet.LoginSuccess original = new Packet.LoginSuccess(playerId, 0.0f, 1.0f, 0.0f, 0.0f, 1200L);
        Packet decoded = PacketCodec.decode(PacketCodec.encode(original));
        assertEquals(original, decoded);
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
        Packet decodedPlayer = PacketCodec.decode(PacketCodec.encode(sealedPlayer));
        assertEquals(sealedPlayer, decodedPlayer);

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
        Packet decodedNpc = PacketCodec.decode(PacketCodec.encode(activeNpc));
        assertEquals(activeNpc, decodedNpc);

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
        Packet decodedMob = PacketCodec.decode(PacketCodec.encode(bannedMob));
        assertEquals(bannedMob, decodedMob);
    }

    @Test
    void shouldRejectEntitySpawnWithInvalidName() {
        UUID id = UUID.randomUUID();
        assertThrows(ProtocolException.class, () ->
                new Packet.EntitySpawn(id, EntityType.MONSTER, "A".repeat(Packet.MAX_NAME_BYTES + 1), 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () ->
                new Packet.EntitySpawn(id, EntityType.MONSTER, "", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () ->
                new Packet.EntitySpawn(id, EntityType.MONSTER, "   ", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
    }

    @Test
    void shouldVerifyPacketTypeAndOpcodeMapping() {
        UUID uuid = UUID.randomUUID();

        Packet login = new Packet.LoginSuccess(uuid, 0f, 0f, 0f, 0f, 10L);
        assertEquals(PacketType.LOGIN_SUCCESS, login.type());
        assertEquals((byte) 0x05, PacketType.LOGIN_SUCCESS.opcode());

        Packet spawn = new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, 0f, 0f, 0f, EntityState.ACTIVE);
        assertEquals(PacketType.ENTITY_SPAWN, spawn.type());
        assertEquals((byte) 0x10, PacketType.ENTITY_SPAWN.opcode());

        Packet despawn = new Packet.EntityDespawn(uuid);
        assertEquals(PacketType.ENTITY_DESPAWN, despawn.type());
        assertEquals((byte) 0x11, PacketType.ENTITY_DESPAWN.opcode());

        Packet pos = new Packet.EntityPosition(uuid, 0f, 0f, 0f, 0f);
        assertEquals(PacketType.ENTITY_POSITION, pos.type());
        assertEquals((byte) 0x03, PacketType.ENTITY_POSITION.opcode());
    }

    @Test
    void shouldRejectNaNCoordinates() {
        assertThrows(ProtocolException.class, () -> new Packet.MoveRequest(Float.NaN, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.MoveRequest(0f, Float.POSITIVE_INFINITY, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(UUID.randomUUID(), Float.NaN, 0f, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(UUID.randomUUID(), 0f, Float.NEGATIVE_INFINITY, 0f, 0f, 10L));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(UUID.randomUUID(), EntityType.MONSTER, "Goblin", 0f, 0f, Float.NaN, 0f, EntityState.ACTIVE));
    }

    @Test
    void shouldRejectInfinityCoordinatesInAllPackets() {
        UUID uuid = UUID.randomUUID();

        // LoginSuccess
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, Float.POSITIVE_INFINITY, 0f, 0f, 0f, 1L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, 0f, Float.NEGATIVE_INFINITY, 0f, 0f, 1L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, 0f, 0f, Float.POSITIVE_INFINITY, 0f, 1L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(uuid, 0f, 0f, 0f, Float.NEGATIVE_INFINITY, 1L));

        // EntitySpawn
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", Float.POSITIVE_INFINITY, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, Float.NEGATIVE_INFINITY, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, 0f, Float.POSITIVE_INFINITY, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(uuid, EntityType.MONSTER, "Goblin", 0f, 0f, 0f, Float.NEGATIVE_INFINITY, EntityState.ACTIVE));

        // EntityPosition
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(uuid, Float.POSITIVE_INFINITY, 0f, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(uuid, 0f, Float.NEGATIVE_INFINITY, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(uuid, 0f, 0f, Float.POSITIVE_INFINITY, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(uuid, 0f, 0f, 0f, Float.NEGATIVE_INFINITY));
    }

    @Test
    void shouldRejectNullOrInvalidEntities() {
        assertThrows(ProtocolException.class, () -> new Packet.EntityPosition(null, 0f, 0f, 0f, 0f));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(null, 0f, 0f, 0f, 0f, 0L));
        assertThrows(ProtocolException.class, () -> new Packet.LoginSuccess(UUID.randomUUID(), 0f, 0f, 0f, 0f, -1L));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(null, EntityType.MONSTER, "Goblin", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(UUID.randomUUID(), null, "Goblin", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(UUID.randomUUID(), EntityType.MONSTER, null, 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(UUID.randomUUID(), EntityType.MONSTER, "   ", 0f, 0f, 0f, 0f, EntityState.ACTIVE));
        assertThrows(ProtocolException.class, () -> new Packet.EntitySpawn(UUID.randomUUID(), EntityType.MONSTER, "Goblin", 0f, 0f, 0f, 0f, null));
        assertThrows(ProtocolException.class, () -> new Packet.EntityDespawn(null));
    }

    @Test
    void shouldRejectNullAndMalformedFramesInCodec() {
        assertThrows(ProtocolException.class, () -> PacketCodec.encode(null));
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(null));
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(new byte[0]));
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(new byte[4])); // Menor que HEADER_SIZE + 1
    }

    @Test
    void shouldRejectUnknownOpcode() {
        byte[] frame = ByteBuffer.allocate(5)
                .putInt(1)
                .put((byte) 0x7F)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(frame));
    }

    @Test
    void shouldRejectUnknownEntityEnums() {
        assertThrows(ProtocolException.class, () -> EntityType.fromId((byte) 0x99));
        assertThrows(ProtocolException.class, () -> EntityState.fromId((byte) 0x99));
    }

    @Test
    void shouldRejectOversizedFrameDeclaration() {
        byte[] frame = ByteBuffer.allocate(5)
                .putInt(PacketCodec.MAX_PACKET_SIZE + 1)
                .put(PacketType.HANDSHAKE.opcode())
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(frame));
    }

    @Test
    void shouldRejectTruncatedPayload() {
        byte[] frame = ByteBuffer.allocate(9)
                .putInt(5)
                .put(PacketType.MOVE_REQUEST.opcode())
                .putFloat(10.0f) // Faltam targetY e targetZ
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(frame));
    }

    @Test
    void shouldRejectTruncatedFramesForNewPackets() {
        // Truncated LoginSuccess (precisa de 41 bytes de corpo: 1 opcode + 16 uuid + 16 floats + 8 tick)
        byte[] truncatedLogin = ByteBuffer.allocate(4 + 17)
                .putInt(17)
                .put(PacketType.LOGIN_SUCCESS.opcode())
                .putLong(1L)
                .putLong(2L)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedLogin));

        // Truncated EntityDespawn (precisa de 17 bytes de corpo: 1 opcode + 16 uuid)
        byte[] truncatedDespawn = ByteBuffer.allocate(4 + 9)
                .putInt(9)
                .put(PacketType.ENTITY_DESPAWN.opcode())
                .putLong(1L) // Apenas metade do UUID (8 bytes)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedDespawn));

        // Truncated EntitySpawn (corta antes das coordenadas e estado)
        byte[] nameBytes = "Goblin".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int incompleteBodySize = 1 + 16 + 1 + 2 + nameBytes.length; // Faltam 16 bytes floats + 1 byte state
        byte[] truncatedSpawn = ByteBuffer.allocate(4 + incompleteBodySize)
                .putInt(incompleteBodySize)
                .put(PacketType.ENTITY_SPAWN.opcode())
                .putLong(1L).putLong(2L)
                .put(EntityType.MONSTER.id())
                .putShort((short) nameBytes.length)
                .put(nameBytes)
                .array();
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(truncatedSpawn));
    }

    @Test
    void shouldRejectTrailingBytes() {
        byte[] valid = PacketCodec.encode(new Packet.MoveRequest(1f, 2f, 3f));
        ByteBuffer tampered = ByteBuffer.allocate(valid.length + 1);
        tampered.putInt(valid.length - 4 + 1); // Declara 1 byte extra
        tampered.put(valid, 4, valid.length - 4);
        tampered.put((byte) 0x00); // Byte lixo
        assertThrows(ProtocolException.class, () -> PacketCodec.decode(tampered.array()));
    }
}
