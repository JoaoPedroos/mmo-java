package com.mmo.shared.protocol;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Formato binario do frame na rede (Big-Endian):
 * [4 bytes: bodyLength] [1 byte: opcode] [N bytes: payload]
 */
public final class PacketCodec {

    public static final int HEADER_SIZE = Integer.BYTES;
    public static final int MAX_PACKET_SIZE = 4096;

    private PacketCodec() {
    }

    public static byte[] encode(Packet packet) {
        if (packet == null) {
            throw new ProtocolException("Pacote nao pode ser nulo.");
        }

        return switch (packet) {
            case Packet.Handshake p -> {
                byte[] nameBytes = p.clientName().getBytes(StandardCharsets.UTF_8);
                int bodySize = 1 + Integer.BYTES + Short.BYTES + nameBytes.length;
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                buf.putInt(p.protocolVersion());
                writeBytesWithLength(buf, nameBytes);
                yield buf.array();
            }
            case Packet.MoveRequest p -> {
                int bodySize = 1 + (Float.BYTES * 3);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                buf.putFloat(p.targetX());
                buf.putFloat(p.targetY());
                buf.putFloat(p.targetZ());
                yield buf.array();
            }
            case Packet.EntityPosition p -> {
                int bodySize = 1 + (Long.BYTES * 2) + (Float.BYTES * 4);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeUuid(buf, p.entityId());
                buf.putFloat(p.x());
                buf.putFloat(p.y());
                buf.putFloat(p.z());
                buf.putFloat(p.yaw());
                yield buf.array();
            }
            case Packet.ChatMessage p -> {
                byte[] senderBytes = p.sender().getBytes(StandardCharsets.UTF_8);
                byte[] msgBytes = p.message().getBytes(StandardCharsets.UTF_8);
                int bodySize = 1 + Short.BYTES + senderBytes.length + Short.BYTES + msgBytes.length;
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeBytesWithLength(buf, senderBytes);
                writeBytesWithLength(buf, msgBytes);
                yield buf.array();
            }
            case Packet.LoginSuccess p -> {
                int bodySize = 1 + (Long.BYTES * 2) + (Float.BYTES * 4) + Long.BYTES;
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeUuid(buf, p.playerEntityId());
                buf.putFloat(p.spawnX());
                buf.putFloat(p.spawnY());
                buf.putFloat(p.spawnZ());
                buf.putFloat(p.spawnYaw());
                buf.putLong(p.serverTick());
                yield buf.array();
            }
            case Packet.EntitySpawn p -> {
                byte[] nameBytes = p.name().getBytes(StandardCharsets.UTF_8);
                int bodySize = 1 + (Long.BYTES * 2) + 1 + Short.BYTES + nameBytes.length + (Float.BYTES * 4) + 1;
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeUuid(buf, p.entityId());
                buf.put(p.entityType().id());
                writeBytesWithLength(buf, nameBytes);
                buf.putFloat(p.x());
                buf.putFloat(p.y());
                buf.putFloat(p.z());
                buf.putFloat(p.yaw());
                buf.put(p.state().id());
                yield buf.array();
            }
            case Packet.EntityDespawn p -> {
                int bodySize = 1 + (Long.BYTES * 2);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeUuid(buf, p.entityId());
                yield buf.array();
            }
            case Packet.AttackRequest p -> {
                int bodySize = 1 + (Long.BYTES * 2) + Short.BYTES;
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeUuid(buf, p.targetEntityId());
                buf.putShort(p.skillId());
                yield buf.array();
            }
            case Packet.EntityVitals p -> {
                int bodySize = 1 + (Long.BYTES * 2) + (Integer.BYTES * 2);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeUuid(buf, p.entityId());
                buf.putInt(p.currentHp());
                buf.putInt(p.maxHp());
                yield buf.array();
            }
            case Packet.CombatHit p -> {
                int bodySize = 1 + (Long.BYTES * 2) + (Long.BYTES * 2) + Short.BYTES + (Integer.BYTES * 2);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeUuid(buf, p.attackerEntityId());
                writeUuid(buf, p.targetEntityId());
                buf.putShort(p.skillId());
                buf.putInt(p.damage());
                buf.putInt(p.targetRemainingHp());
                yield buf.array();
            }
            case Packet.InteractRequest p -> {
                int bodySize = 1 + (Long.BYTES * 2);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                writeUuid(buf, p.targetEntityId());
                yield buf.array();
            }
            case Packet.PlayerProgression p -> {
                int skillCount = p.unlockedSkillIds().size();
                int bodySize = 1 + (Integer.BYTES * 7) + 1 + (Short.BYTES * skillCount);
                ByteBuffer buf = allocateFrame(bodySize, p.type());
                buf.putInt(p.combatLevel());
                buf.putInt(p.combatKills());
                buf.putInt(p.miningLevel());
                buf.putInt(p.miningCount());
                buf.putInt(p.oreBalance());
                buf.putInt(p.weaponRefineLevel());
                buf.putInt(p.totalAttackDamage());
                buf.put((byte) skillCount);
                for (int i = 0; i < skillCount; i++) {
                    buf.putShort(p.unlockedSkillIds().get(i));
                }
                yield buf.array();
            }
        };
    }

    public static Packet decode(byte[] frame) {
        if (frame == null || frame.length < HEADER_SIZE + 1) {
            throw new ProtocolException("Frame incompleto ou nulo.");
        }

        ByteBuffer buf = ByteBuffer.wrap(frame);
        int bodyLength = buf.getInt();

        if (bodyLength < 1 || bodyLength > MAX_PACKET_SIZE) {
            throw new ProtocolException("Tamanho de pacote fora dos limites: " + bodyLength);
        }
        if (buf.remaining() != bodyLength) {
            throw new ProtocolException(
                    "Frame inconsistente: esperado " + bodyLength + " bytes, recebido " + buf.remaining()
            );
        }

        PacketType type = PacketType.fromOpcode(buf.get());

        Packet packet = switch (type) {
            case HANDSHAKE -> {
                requireRemaining(buf, Integer.BYTES);
                int version = buf.getInt();
                String clientName = readString(buf, Packet.MAX_NAME_BYTES);
                yield new Packet.Handshake(version, clientName);
            }
            case MOVE_REQUEST -> {
                requireRemaining(buf, Float.BYTES * 3);
                yield new Packet.MoveRequest(buf.getFloat(), buf.getFloat(), buf.getFloat());
            }
            case ENTITY_POSITION -> {
                UUID entityId = readUuid(buf);
                requireRemaining(buf, Float.BYTES * 4);
                yield new Packet.EntityPosition(
                        entityId, buf.getFloat(), buf.getFloat(), buf.getFloat(), buf.getFloat()
                );
            }
            case CHAT_MESSAGE -> {
                String sender = readString(buf, Packet.MAX_NAME_BYTES);
                String message = readString(buf, Packet.MAX_MESSAGE_BYTES);
                yield new Packet.ChatMessage(sender, message);
            }
            case LOGIN_SUCCESS -> {
                UUID playerId = readUuid(buf);
                requireRemaining(buf, (Float.BYTES * 4) + Long.BYTES);
                yield new Packet.LoginSuccess(
                        playerId,
                        buf.getFloat(),
                        buf.getFloat(),
                        buf.getFloat(),
                        buf.getFloat(),
                        buf.getLong()
                );
            }
            case ENTITY_SPAWN -> {
                UUID entityId = readUuid(buf);
                requireRemaining(buf, 1);
                EntityType entityType = EntityType.fromId(buf.get());
                String name = readString(buf, Packet.MAX_NAME_BYTES);
                requireRemaining(buf, (Float.BYTES * 4) + 1);
                float x = buf.getFloat();
                float y = buf.getFloat();
                float z = buf.getFloat();
                float yaw = buf.getFloat();
                EntityState state = EntityState.fromId(buf.get());
                yield new Packet.EntitySpawn(entityId, entityType, name, x, y, z, yaw, state);
            }
            case ENTITY_DESPAWN -> {
                UUID entityId = readUuid(buf);
                yield new Packet.EntityDespawn(entityId);
            }
            case ATTACK_REQUEST -> {
                UUID targetEntityId = readUuid(buf);
                requireRemaining(buf, Short.BYTES);
                short skillId = buf.getShort();
                yield new Packet.AttackRequest(targetEntityId, skillId);
            }
            case ENTITY_VITALS -> {
                UUID entityId = readUuid(buf);
                requireRemaining(buf, Integer.BYTES * 2);
                int currentHp = buf.getInt();
                int maxHp = buf.getInt();
                yield new Packet.EntityVitals(entityId, currentHp, maxHp);
            }
            case COMBAT_HIT -> {
                UUID attackerEntityId = readUuid(buf);
                UUID targetEntityId = readUuid(buf);
                requireRemaining(buf, Short.BYTES + (Integer.BYTES * 2));
                short skillId = buf.getShort();
                int damage = buf.getInt();
                int targetRemainingHp = buf.getInt();
                yield new Packet.CombatHit(attackerEntityId, targetEntityId, skillId, damage, targetRemainingHp);
            }
            case INTERACT_REQUEST -> {
                UUID targetEntityId = readUuid(buf);
                yield new Packet.InteractRequest(targetEntityId);
            }
            case PLAYER_PROGRESSION -> {
                requireRemaining(buf, (Integer.BYTES * 7) + 1);
                int combatLevel = buf.getInt();
                int combatKills = buf.getInt();
                int miningLevel = buf.getInt();
                int miningCount = buf.getInt();
                int oreBalance = buf.getInt();
                int weaponRefineLevel = buf.getInt();
                int totalAttackDamage = buf.getInt();
                int skillCount = Byte.toUnsignedInt(buf.get());
                if (skillCount > Packet.MAX_UNLOCKED_SKILLS) {
                    throw new ProtocolException("skillCount acima do limite: " + skillCount);
                }
                requireRemaining(buf, Short.BYTES * skillCount);
                List<Short> skillIds = new ArrayList<>(skillCount);
                for (int i = 0; i < skillCount; i++) {
                    skillIds.add(buf.getShort());
                }
                yield new Packet.PlayerProgression(
                        combatLevel,
                        combatKills,
                        miningLevel,
                        miningCount,
                        oreBalance,
                        weaponRefineLevel,
                        totalAttackDamage,
                        skillIds
                );
            }
        };

        if (buf.hasRemaining()) {
            throw new ProtocolException("Bytes extras inesperados no final do pacote: " + buf.remaining());
        }

        return packet;
    }

    private static ByteBuffer allocateFrame(int bodySize, PacketType type) {
        if (bodySize > MAX_PACKET_SIZE) {
            throw new ProtocolException("Pacote excede o tamanho maximo permitido: " + bodySize);
        }
        ByteBuffer buf = ByteBuffer.allocate(HEADER_SIZE + bodySize);
        buf.putInt(bodySize);
        buf.put(type.opcode());
        return buf;
    }

    private static void writeBytesWithLength(ByteBuffer buf, byte[] bytes) {
        buf.putShort((short) bytes.length);
        buf.put(bytes);
    }

    private static String readString(ByteBuffer buf, int maxUtf8Bytes) {
        requireRemaining(buf, Short.BYTES);
        int len = Short.toUnsignedInt(buf.getShort());
        if (len == 0 || len > maxUtf8Bytes) {
            throw new ProtocolException("Comprimento de string invalido: " + len);
        }
        requireRemaining(buf, len);
        byte[] bytes = new byte[len];
        buf.get(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void writeUuid(ByteBuffer buf, UUID uuid) {
        if (uuid == null) {
            throw new ProtocolException("UUID nao pode ser nulo.");
        }
        buf.putLong(uuid.getMostSignificantBits());
        buf.putLong(uuid.getLeastSignificantBits());
    }

    private static UUID readUuid(ByteBuffer buf) {
        requireRemaining(buf, Long.BYTES * 2);
        return new UUID(buf.getLong(), buf.getLong());
    }

    private static void requireRemaining(ByteBuffer buf, int needed) {
        if (buf.remaining() < needed) {
            throw new ProtocolException(
                    "Payload truncado: precisava de " + needed + " bytes, restam " + buf.remaining()
            );
        }
    }
}
