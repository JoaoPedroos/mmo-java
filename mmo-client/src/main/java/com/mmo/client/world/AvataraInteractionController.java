package com.mmo.client.world;

import com.mmo.client.hud.HudState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;

import java.util.List;
import java.util.UUID;

/**
 * Controlador headless de Click-to-Move, Target Lock e Click-to-Interact estilo AVATARA / MIR4.
 *
 * 100% subordinado ao servidor autoritativo: apenas gera os mesmos pacotes de intencao
 * ({@link Packet.MoveRequest}, {@link Packet.AttackRequest}, {@link Packet.InteractRequest})
 * quando o jogador clica no mundo 3D. Movimento manual (WASD) cancela imediatamente o destino de clique.
 */
public final class AvataraInteractionController {

    private static final float CLICK_PICK_RADIUS = 2.25f;
    private static final float MOVE_STOP_EPSILON = 0.28f;
    private static final float ATTACK_STOP_RANGE = 2.15f;
    private static final float INTERACT_STOP_RANGE = 2.35f;
    private static final float STEP_LOOKAHEAD = 0.65f;

    private UUID selectedTargetId = null;
    private boolean autoApproachTarget = false;
    private boolean hasMoveDestination = false;
    private float moveDestX = 0.0f;
    private float moveDestZ = 0.0f;
    private float destBeaconPulse = 0.0f;

    public UUID selectedTargetId() {
        return selectedTargetId;
    }

    public boolean hasMoveDestination() {
        return hasMoveDestination;
    }

    public float moveDestX() {
        return moveDestX;
    }

    public float moveDestZ() {
        return moveDestZ;
    }

    public float destBeaconPulse() {
        return destBeaconPulse;
    }

    public void updateVisualTimers(float deltaTime) {
        if (Float.isFinite(deltaTime) && deltaTime > 0f) {
            destBeaconPulse += deltaTime * 4.5f;
        }
    }

    /**
     * Registra um clique esquerdo no ponto (worldX, worldZ) do plano do chao Y=0.
     * Se houver um monstro/NPC/veio/bau proximo ao ponto clicado, trava o alvo e inicia aproximacao.
     * Caso contrario, caminha ate (worldX, worldZ).
     */
    public void handleWorldClick(ClientWorldState worldState, float worldX, float worldZ) {
        if (!Float.isFinite(worldX) || !Float.isFinite(worldZ)) {
            return;
        }
        VisualEntity picked = pickEntityNear(worldState, worldX, worldZ, CLICK_PICK_RADIUS);
        if (picked != null) {
            this.selectedTargetId = picked.entityId();
            this.autoApproachTarget = true;
            this.hasMoveDestination = false;
            return;
        }

        this.autoApproachTarget = false;
        this.hasMoveDestination = true;
        this.moveDestX = Math.max(-39.5f, Math.min(39.5f, worldX));
        this.moveDestZ = Math.max(-39.5f, Math.min(39.5f, worldZ));
        this.destBeaconPulse = 0.0f;
    }

    public void cancelClickMovement() {
        this.hasMoveDestination = false;
        this.autoApproachTarget = false;
    }

    public void clearSelection() {
        this.selectedTargetId = null;
        this.autoApproachTarget = false;
        this.hasMoveDestination = false;
    }

    public VisualEntity resolveSelectedTarget(ClientWorldState worldState) {
        if (selectedTargetId == null || worldState == null) {
            return null;
        }
        int count = worldState.entityCount();
        for (int i = 0; i < count; i++) {
            VisualEntity e = worldState.entityAt(i);
            if (!e.isLocalPlayer() && selectedTargetId.equals(e.entityId())) {
                return e;
            }
        }
        selectedTargetId = null;
        autoApproachTarget = false;
        return null;
    }

    /**
     * Gera o proximo {@link Packet.MoveRequest} para Click-to-Move ou aproximacao automatica ao alvo clicado.
     */
    public Packet.MoveRequest computeClickMoveRequest(ClientWorldState worldState) {
        VisualEntity local = worldState != null ? worldState.localPlayer() : null;
        if (local == null) {
            return null;
        }

        if (autoApproachTarget) {
            VisualEntity target = resolveSelectedTarget(worldState);
            if (target == null) {
                return null;
            }
            float stopRange = (target.entityType() == EntityType.MONSTER)
                    ? (target.isBoss() ? ATTACK_STOP_RANGE + 0.35f : ATTACK_STOP_RANGE)
                    : INTERACT_STOP_RANGE;
            return stepToward(local, target.renderX(), target.renderZ(), stopRange, false);
        }

        if (hasMoveDestination) {
            Packet.MoveRequest req = stepToward(local, moveDestX, moveDestZ, MOVE_STOP_EPSILON, true);
            if (req == null) {
                hasMoveDestination = false;
            }
            return req;
        }
        return null;
    }

    /**
     * Se o jogador clicou em um monstro e ja alcancou distancia de combate, dispara ataque/skill automaticamente.
     */
    public Packet.AttackRequest computeClickAttackRequest(ClientWorldState worldState, HudState hudState) {
        if (!autoApproachTarget) {
            return null;
        }
        VisualEntity local = worldState.localPlayer();
        VisualEntity target = resolveSelectedTarget(worldState);
        if (local == null || target == null || target.entityType() != EntityType.MONSTER) {
            return null;
        }
        float dx = target.renderX() - local.renderX();
        float dz = target.renderZ() - local.renderZ();
        float maxDist = target.isBoss() ? 2.8f : 2.5f;
        if ((dx * dx + dz * dz) > (maxDist * maxDist)) {
            return null;
        }

        short chosenSkill = 0;
        Packet.PlayerProgression prog = worldState.progression();
        if (prog != null && hudState != null) {
            List<Short> unlocked = prog.unlockedSkillIds();
            for (int i = unlocked.size() - 1; i >= 0; i--) {
                short id = unlocked.get(i);
                if (id > 0 && hudState.isSkillReady(id)) {
                    chosenSkill = id;
                    break;
                }
            }
        }
        if (hudState != null && hudState.isSkillReady(chosenSkill)) {
            hudState.triggerSkillCooldown(chosenSkill);
        }
        return new Packet.AttackRequest(target.entityId(), chosenSkill);
    }

    /**
     * Se o jogador clicou em um Veio, Bau de World Boss ou NPC Ferreiro e chegou perto, interage uma vez!
     */
    public Packet.InteractRequest computeClickInteractRequest(ClientWorldState worldState) {
        if (!autoApproachTarget) {
            return null;
        }
        VisualEntity local = worldState.localPlayer();
        VisualEntity target = resolveSelectedTarget(worldState);
        if (local == null || target == null) {
            return null;
        }
        if (target.entityType() != EntityType.RESOURCE_NODE && target.entityType() != EntityType.NPC) {
            return null;
        }
        float dx = target.renderX() - local.renderX();
        float dz = target.renderZ() - local.renderZ();
        if ((dx * dx + dz * dz) > (2.8f * 2.8f)) {
            return null;
        }
        if (target.entityType() == EntityType.NPC || target.isBossChest()) {
            // Para bau ou NPC Ferreiro, interage uma vez ao chegar para nao refinar infinitamente sem querer
            autoApproachTarget = false;
        }
        return new Packet.InteractRequest(target.entityId());
    }

    private static Packet.MoveRequest stepToward(
            VisualEntity local,
            float destX,
            float destZ,
            float stopDist,
            boolean snapFinal
    ) {
        float dx = destX - local.renderX();
        float dz = destZ - local.renderZ();
        float distSq = dx * dx + dz * dz;
        if (distSq <= stopDist * stopDist) {
            return null;
        }
        float dist = (float) Math.sqrt(distSq);
        float nx = dx / dist;
        float nz = dz / dist;
        float step = snapFinal ? Math.min(STEP_LOOKAHEAD, dist) : STEP_LOOKAHEAD;
        float tx = local.renderX() + nx * step;
        float tz = local.renderZ() + nz * step;
        return new Packet.MoveRequest(tx, local.renderY(), tz);
    }

    private static VisualEntity pickEntityNear(ClientWorldState worldState, float wx, float wz, float maxRadius) {
        if (worldState == null) {
            return null;
        }
        VisualEntity best = null;
        float bestDistSq = maxRadius * maxRadius;
        int count = worldState.entityCount();
        for (int i = 0; i < count; i++) {
            VisualEntity e = worldState.entityAt(i);
            if (e.isLocalPlayer() || e.entityType() == EntityType.PLAYER) {
                continue;
            }
            float rBonus = e.isBoss() ? 0.75f : 0.0f;
            float dx = e.renderX() - wx;
            float dz = e.renderZ() - wz;
            float d2 = (dx * dx + dz * dz) - (rBonus * rBonus);
            if (d2 <= bestDistSq) {
                bestDistSq = d2;
                best = e;
            }
        }
        return best;
    }
}
