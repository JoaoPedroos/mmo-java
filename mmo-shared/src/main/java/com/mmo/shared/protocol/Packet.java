package com.mmo.shared.protocol;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

public sealed interface Packet permits
        Packet.Handshake,
        Packet.MoveRequest,
        Packet.EntityPosition,
        Packet.ChatMessage,
        Packet.LoginSuccess,
        Packet.EntitySpawn,
        Packet.EntityDespawn,
        Packet.AttackRequest,
        Packet.EntityVitals,
        Packet.CombatHit,
        Packet.InteractRequest,
        Packet.PlayerProgression {

    int MAX_NAME_BYTES = 32;
    int MAX_MESSAGE_BYTES = 256;
    int MAX_UNLOCKED_SKILLS = 32;

    PacketType type();

    record Handshake(int protocolVersion, String clientName) implements Packet {
        public Handshake {
            if (protocolVersion <= 0) {
                throw new ProtocolException("Versao de protocolo invalida: " + protocolVersion);
            }
            validateText("clientName", clientName, MAX_NAME_BYTES);
        }

        @Override
        public PacketType type() {
            return PacketType.HANDSHAKE;
        }
    }

    record MoveRequest(float targetX, float targetY, float targetZ) implements Packet {
        public MoveRequest {
            validateFinite("targetX", targetX);
            validateFinite("targetY", targetY);
            validateFinite("targetZ", targetZ);
        }

        @Override
        public PacketType type() {
            return PacketType.MOVE_REQUEST;
        }
    }

    record EntityPosition(UUID entityId, float x, float y, float z, float yaw) implements Packet {
        public EntityPosition {
            validateNotNull("entityId", entityId);
            validateFinite("x", x);
            validateFinite("y", y);
            validateFinite("z", z);
            validateFinite("yaw", yaw);
        }

        @Override
        public PacketType type() {
            return PacketType.ENTITY_POSITION;
        }
    }

    record ChatMessage(String sender, String message) implements Packet {
        public ChatMessage {
            validateText("sender", sender, MAX_NAME_BYTES);
            validateText("message", message, MAX_MESSAGE_BYTES);
        }

        @Override
        public PacketType type() {
            return PacketType.CHAT_MESSAGE;
        }
    }

    record LoginSuccess(UUID playerEntityId, float spawnX, float spawnY, float spawnZ, float spawnYaw, long serverTick) implements Packet {
        public LoginSuccess {
            validateNotNull("playerEntityId", playerEntityId);
            validateFinite("spawnX", spawnX);
            validateFinite("spawnY", spawnY);
            validateFinite("spawnZ", spawnZ);
            validateFinite("spawnYaw", spawnYaw);
            if (serverTick < 0) {
                throw new ProtocolException("serverTick deve ser nao-negativo: " + serverTick);
            }
        }

        @Override
        public PacketType type() {
            return PacketType.LOGIN_SUCCESS;
        }
    }

    record EntitySpawn(UUID entityId, EntityType entityType, String name, float x, float y, float z, float yaw, EntityState state) implements Packet {
        public EntitySpawn {
            validateNotNull("entityId", entityId);
            validateNotNull("entityType", entityType);
            validateText("name", name, MAX_NAME_BYTES);
            validateFinite("x", x);
            validateFinite("y", y);
            validateFinite("z", z);
            validateFinite("yaw", yaw);
            validateNotNull("state", state);
        }

        @Override
        public PacketType type() {
            return PacketType.ENTITY_SPAWN;
        }
    }

    record EntityDespawn(UUID entityId) implements Packet {
        public EntityDespawn {
            validateNotNull("entityId", entityId);
        }

        @Override
        public PacketType type() {
            return PacketType.ENTITY_DESPAWN;
        }
    }

    record AttackRequest(UUID targetEntityId, short skillId) implements Packet {
        public AttackRequest {
            validateNotNull("targetEntityId", targetEntityId);
            if (skillId < 0) {
                throw new ProtocolException("skillId deve ser nao-negativo: " + skillId);
            }
        }

        @Override
        public PacketType type() {
            return PacketType.ATTACK_REQUEST;
        }
    }

    record EntityVitals(UUID entityId, int currentHp, int maxHp) implements Packet {
        public EntityVitals {
            validateNotNull("entityId", entityId);
            if (maxHp <= 0) {
                throw new ProtocolException("maxHp deve ser positivo: " + maxHp);
            }
            if (currentHp < 0 || currentHp > maxHp) {
                throw new ProtocolException("currentHp fora do intervalo [0, maxHp]: " + currentHp + "/" + maxHp);
            }
        }

        @Override
        public PacketType type() {
            return PacketType.ENTITY_VITALS;
        }
    }

    record CombatHit(
            UUID attackerEntityId,
            UUID targetEntityId,
            short skillId,
            int damage,
            int targetRemainingHp
    ) implements Packet {
        public CombatHit {
            validateNotNull("attackerEntityId", attackerEntityId);
            validateNotNull("targetEntityId", targetEntityId);
            if (skillId < 0) {
                throw new ProtocolException("skillId deve ser nao-negativo: " + skillId);
            }
            if (damage < 0) {
                throw new ProtocolException("damage deve ser nao-negativo: " + damage);
            }
            if (targetRemainingHp < 0) {
                throw new ProtocolException("targetRemainingHp deve ser nao-negativo: " + targetRemainingHp);
            }
        }

        @Override
        public PacketType type() {
            return PacketType.COMBAT_HIT;
        }
    }

    record InteractRequest(UUID targetEntityId) implements Packet {
        public InteractRequest {
            validateNotNull("targetEntityId", targetEntityId);
        }

        @Override
        public PacketType type() {
            return PacketType.INTERACT_REQUEST;
        }
    }

    record PlayerProgression(
            int combatLevel,
            int combatKills,
            int miningLevel,
            int miningCount,
            int oreBalance,
            int weaponRefineLevel,
            int totalAttackDamage,
            List<Short> unlockedSkillIds
    ) implements Packet {
        public PlayerProgression {
            if (combatLevel <= 0 || miningLevel <= 0 || totalAttackDamage <= 0) {
                throw new ProtocolException("combatLevel, miningLevel e totalAttackDamage devem ser > 0.");
            }
            if (combatKills < 0 || miningCount < 0 || oreBalance < 0 || weaponRefineLevel < 0) {
                throw new ProtocolException("Contadores de progressao nao podem ser negativos.");
            }
            validateNotNull("unlockedSkillIds", unlockedSkillIds);
            if (unlockedSkillIds.size() > MAX_UNLOCKED_SKILLS) {
                throw new ProtocolException("Quantidade de skills excede limite: " + unlockedSkillIds.size());
            }
            for (int i = 0; i < unlockedSkillIds.size(); i++) {
                Short skillId = unlockedSkillIds.get(i);
                if (skillId == null || skillId < 0) {
                    throw new ProtocolException("skillId invalido na lista de progressao: " + skillId);
                }
            }
            unlockedSkillIds = List.copyOf(unlockedSkillIds);
        }

        @Override
        public PacketType type() {
            return PacketType.PLAYER_PROGRESSION;
        }
    }

    private static void validateNotNull(String field, Object value) {
        if (value == null) {
            throw new ProtocolException("Campo " + field + " nao pode ser nulo.");
        }
    }

    private static void validateFinite(String field, float value) {
        if (!Float.isFinite(value)) {
            throw new ProtocolException("Campo " + field + " nao pode ser NaN ou Infinity.");
        }
    }

    private static void validateText(String field, String value, int maxBytes) {
        if (value == null || value.isBlank()) {
            throw new ProtocolException("Campo " + field + " nao pode ser nulo ou vazio.");
        }
        int byteLength = value.getBytes(StandardCharsets.UTF_8).length;
        if (byteLength > maxBytes) {
            throw new ProtocolException(
                    "Campo " + field + " excede o limite de " + maxBytes + " bytes UTF-8."
            );
        }
    }
}
