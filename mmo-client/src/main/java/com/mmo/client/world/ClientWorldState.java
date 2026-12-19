package com.mmo.client.world;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Gerenciador de estado visual do cliente desacoplado de OpenGL/GLFW.
 * Consome pacotes recebidos do servidor na thread principal e mantem as entidades
 * interpoladas para renderizacao sem alocacoes no loop.
 */
public final class ClientWorldState {

    private final List<VisualEntity> entities = new ArrayList<>();
    private final Map<UUID, VisualEntity> entitiesById = new HashMap<>();

    private String localPlayerName = "Player";
    private UUID localPlayerId;
    private long lastServerTick = 0L;
    private Packet.ChatMessage lastChatMessage;
    private Packet.PlayerProgression progression;

    public void setLocalPlayerName(String localPlayerName) {
        if (localPlayerName != null && !localPlayerName.isBlank()) {
            this.localPlayerName = localPlayerName;
        }
    }

    public void applyPacket(Packet packet) {
        if (packet == null) {
            return;
        }
        switch (packet) {
            case Packet.LoginSuccess login -> handleLoginSuccess(login);
            case Packet.EntitySpawn spawn -> handleEntitySpawn(spawn);
            case Packet.EntityPosition pos -> handleEntityPosition(pos);
            case Packet.EntityDespawn despawn -> handleEntityDespawn(despawn);
            case Packet.ChatMessage chat -> this.lastChatMessage = chat;
            case Packet.Handshake ignored -> {
            }
            case Packet.MoveRequest ignored -> {
            }
            case Packet.AttackRequest ignored -> {
            }
            case Packet.InteractRequest ignored -> {
            }
            case Packet.EntityVitals vitals -> handleEntityVitals(vitals);
            case Packet.CombatHit hit -> handleCombatHit(hit);
            case Packet.PlayerProgression prog -> this.progression = prog;
        }
    }

    private void handleEntityVitals(Packet.EntityVitals vitals) {
        VisualEntity entity = entitiesById.get(vitals.entityId());
        if (entity != null) {
            entity.applyVitals(vitals.currentHp(), vitals.maxHp());
        }
    }

    private void handleCombatHit(Packet.CombatHit hit) {
        VisualEntity attacker = entitiesById.get(hit.attackerEntityId());
        if (attacker != null) {
            attacker.triggerAttackSwing();
        }
        VisualEntity target = entitiesById.get(hit.targetEntityId());
        if (target != null) {
            target.triggerHitFlash();
            target.applyRemainingHp(hit.targetRemainingHp());
        }
    }

    private void handleLoginSuccess(Packet.LoginSuccess login) {
        this.localPlayerId = login.playerEntityId();
        this.lastServerTick = login.serverTick();

        VisualEntity existing = entitiesById.get(localPlayerId);
        if (existing != null) {
            existing.snapTo(login.spawnX(), login.spawnY(), login.spawnZ(), login.spawnYaw());
            return;
        }

        VisualEntity local = new VisualEntity(
                localPlayerId,
                EntityType.PLAYER,
                localPlayerName,
                EntityState.ACTIVE,
                true,
                login.spawnX(),
                login.spawnY(),
                login.spawnZ(),
                login.spawnYaw()
        );
        entities.add(local);
        entitiesById.put(localPlayerId, local);
    }

    private void handleEntitySpawn(Packet.EntitySpawn spawn) {
        VisualEntity existing = entitiesById.get(spawn.entityId());
        if (existing != null) {
            existing.updateMetadata(spawn.name(), spawn.state());
            existing.snapTo(spawn.x(), spawn.y(), spawn.z(), spawn.yaw());
            return;
        }

        boolean isLocal = spawn.entityId().equals(localPlayerId);
        VisualEntity entity = new VisualEntity(
                spawn.entityId(),
                spawn.entityType(),
                spawn.name(),
                spawn.state(),
                isLocal,
                spawn.x(),
                spawn.y(),
                spawn.z(),
                spawn.yaw()
        );
        entities.add(entity);
        entitiesById.put(spawn.entityId(), entity);
    }

    private void handleEntityPosition(Packet.EntityPosition pos) {
        VisualEntity entity = entitiesById.get(pos.entityId());
        if (entity != null) {
            entity.applyAuthoritativeTarget(pos.x(), pos.y(), pos.z(), pos.yaw());
        }
    }

    private void handleEntityDespawn(Packet.EntityDespawn despawn) {
        VisualEntity removed = entitiesById.remove(despawn.entityId());
        if (removed != null) {
            entities.remove(removed);
        }
        if (despawn.entityId().equals(localPlayerId)) {
            localPlayerId = null;
        }
    }

    public void update(float deltaTime) {
        for (int i = 0; i < entities.size(); i++) {
            entities.get(i).interpolate(deltaTime);
        }
    }

    public VisualEntity findNearestMonster(float maxRange) {
        VisualEntity local = localPlayer();
        if (local == null || !Float.isFinite(maxRange) || maxRange <= 0.0f) {
            return null;
        }
        float bestDistSq = maxRange * maxRange;
        VisualEntity nearest = null;
        for (int i = 0; i < entities.size(); i++) {
            VisualEntity candidate = entities.get(i);
            if (candidate.entityType() != EntityType.MONSTER || candidate.state() != EntityState.ACTIVE) {
                continue;
            }
            float dx = candidate.targetX() - local.targetX();
            float dz = candidate.targetZ() - local.targetZ();
            float distSq = (dx * dx) + (dz * dz);
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                nearest = candidate;
            }
        }
        return nearest;
    }

    public VisualEntity findNearestInteractable(float maxRange) {
        VisualEntity local = localPlayer();
        if (local == null || !Float.isFinite(maxRange) || maxRange <= 0.0f) {
            return null;
        }
        float bestDistSq = maxRange * maxRange;
        VisualEntity nearest = null;
        for (int i = 0; i < entities.size(); i++) {
            VisualEntity candidate = entities.get(i);
            EntityType type = candidate.entityType();
            if ((type != EntityType.RESOURCE_NODE && type != EntityType.NPC)
                    || candidate.state() != EntityState.ACTIVE) {
                continue;
            }
            float dx = candidate.targetX() - local.targetX();
            float dz = candidate.targetZ() - local.targetZ();
            float distSq = (dx * dx) + (dz * dz);
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                nearest = candidate;
            }
        }
        return nearest;
    }

    public Short unlockedSkillAtSlot(int slotIndex) {
        if (progression == null || slotIndex < 0 || slotIndex >= progression.unlockedSkillIds().size()) {
            return null;
        }
        return progression.unlockedSkillIds().get(slotIndex);
    }

    public Packet.PlayerProgression progression() {
        return progression;
    }

    public VisualEntity localPlayer() {
        return localPlayerId != null ? entitiesById.get(localPlayerId) : null;
    }

    public VisualEntity findEntity(UUID entityId) {
        return entitiesById.get(entityId);
    }

    public int entityCount() {
        return entities.size();
    }

    public VisualEntity entityAt(int index) {
        return entities.get(index);
    }

    public UUID localPlayerId() {
        return localPlayerId;
    }

    public long lastServerTick() {
        return lastServerTick;
    }

    public Packet.ChatMessage lastChatMessage() {
        return lastChatMessage;
    }

    public void clear() {
        entities.clear();
        entitiesById.clear();
        localPlayerId = null;
        lastServerTick = 0L;
        lastChatMessage = null;
        progression = null;
    }
}
