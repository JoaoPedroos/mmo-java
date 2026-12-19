package com.mmo.client.world;

import com.mmo.client.hud.HudState;
import com.mmo.shared.protocol.Packet;

import java.util.List;

/**
 * Controlador de Combate Automatico (tecla B, estilo Avatara / MIR4).
 *
 * NAO possui autoridade de gameplay: apenas gera pacotes padrao MOVE_REQUEST e
 * ATTACK_REQUEST no ritmo normal, mantendo todas as validacoes de velocidade,
 * alcance, skill despertada e cooldown 100% no mmo-server.
 */
public final class AutoCombatController {

    public static final float SCAN_RANGE = 32.0f;
    public static final float ENGAGE_RANGE = 2.25f;
    private static final float MOVE_STEP_LOOKAHEAD = 0.525f;

    private boolean enabled = false;

    public boolean isEnabled() {
        return enabled;
    }

    public boolean toggle() {
        this.enabled = !this.enabled;
        return this.enabled;
    }

    public void disable() {
        this.enabled = false;
    }

    /**
     * Calcula o proximo pedido de movimento em direcao ao monstro mais proximo fora do alcance melee.
     * Retorna null se desativado, sem monstro ou ja dentro do alcance de ataque.
     */
    public Packet.MoveRequest computeMoveRequest(ClientWorldState worldState) {
        if (!enabled || worldState == null) {
            return null;
        }
        VisualEntity local = worldState.localPlayer();
        if (local == null) {
            return null;
        }
        VisualEntity target = worldState.findNearestMonster(SCAN_RANGE);
        if (target == null) {
            return null;
        }

        float dx = target.targetX() - local.targetX();
        float dz = target.targetZ() - local.targetZ();
        float distSq = (dx * dx) + (dz * dz);
        if (distSq <= ENGAGE_RANGE * ENGAGE_RANGE) {
            return null;
        }

        float dist = (float) Math.sqrt(distSq);
        float step = Math.min(MOVE_STEP_LOOKAHEAD, dist - (ENGAGE_RANGE * 0.7f));
        if (step <= 0.01f) {
            return null;
        }

        float nextX = local.targetX() + ((dx / dist) * step);
        float nextZ = local.targetZ() + ((dz / dist) * step);
        return new Packet.MoveRequest(nextX, local.targetY(), nextZ);
    }

    /**
     * Escolhe a melhor skill despertada pronta (priorizando maior skillId / raridade)
     * e retorna o ATTACK_REQUEST quando dentro do alcance do monstro mais proximo.
     */
    public Packet.AttackRequest computeAttackRequest(ClientWorldState worldState, HudState hudState) {
        if (!enabled || worldState == null) {
            return null;
        }
        VisualEntity local = worldState.localPlayer();
        if (local == null) {
            return null;
        }
        VisualEntity target = worldState.findNearestMonster(SCAN_RANGE);
        if (target == null) {
            return null;
        }

        float dx = target.targetX() - local.targetX();
        float dz = target.targetZ() - local.targetZ();
        float distSq = (dx * dx) + (dz * dz);
        if (distSq > (ENGAGE_RANGE + 0.30f) * (ENGAGE_RANGE + 0.30f)) {
            return null;
        }

        short bestSkill = selectBestReadySkill(worldState, hudState);
        return new Packet.AttackRequest(target.entityId(), bestSkill);
    }

    /**
     * Quando o Combate Automatico esta ligado e o HP cai para <= 55%, aciona a Pocao de Vida [Q].
     */
    public Packet.InteractRequest computeHealRequest(ClientWorldState worldState, HudState hudState) {
        if (!enabled || worldState == null) {
            return null;
        }
        VisualEntity local = worldState.localPlayer();
        if (local == null || !local.hasVitals() || local.hpRatio() > 0.55f) {
            return null;
        }
        if (hudState != null && !hudState.isHealReady()) {
            return null;
        }
        return new Packet.InteractRequest(local.entityId());
    }

    private static short selectBestReadySkill(ClientWorldState worldState, HudState hudState) {
        Packet.PlayerProgression prog = worldState.progression();
        if (prog == null || prog.unlockedSkillIds().isEmpty()) {
            return 0;
        }
        List<Short> unlocked = prog.unlockedSkillIds();
        short chosen = 0;
        for (int i = 0; i < unlocked.size(); i++) {
            short candidate = unlocked.get(i);
            if (candidate > chosen && (hudState == null || hudState.isSkillReady(candidate))) {
                chosen = candidate;
            }
        }
        return chosen;
    }
}
