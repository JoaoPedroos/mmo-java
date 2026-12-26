package com.mmo.server.world;

import java.util.Random;

/**
 * Resolvedor autoritativo de combate RPG (estilo Lineage 2 / Shaiya / Avatara / MIR4).
 *
 * Regra fundamental de Precisao (ACC) vs Evasao (EVA):
 * - Se attacker.accuracy <= target.evasion * 0.50 (ex: ACC 1000 vs EVA 2000), a chance de acerto e 0% (ESQUIVA garantida).
 * - Entre 50% e 100% da EVA do alvo, a chance sobe linearmente de 0% ate 85%.
 * - Acima de 100% da EVA do alvo, escala suavemente de 85% ate o teto de 98%.
 */
public final class CombatResolver {

    public static final float ZERO_HIT_RATIO_THRESHOLD = 0.50f;
    public static final float EQUAL_STAT_HIT_CHANCE = 0.85f;
    public static final float MAX_HIT_CHANCE = 1.00f;
    public static final float DEFENSE_MITIGATION_CONSTANT = 100.0f;

    private CombatResolver() {
    }

    public record Outcome(boolean hit, boolean critical, int damage, float hitChance) {
    }

    public static float computeHitChance(int attackerAccuracy, int targetEvasion) {
        if (targetEvasion <= 0) {
            return 1.0f;
        }
        if (attackerAccuracy <= 0) {
            return 0.0f;
        }
        float ratio = (float) attackerAccuracy / (float) targetEvasion;
        if (ratio <= ZERO_HIT_RATIO_THRESHOLD) {
            return 0.0f;
        }
        if (ratio < 1.0f) {
            float progress = (ratio - ZERO_HIT_RATIO_THRESHOLD) / (1.0f - ZERO_HIT_RATIO_THRESHOLD);
            return progress * EQUAL_STAT_HIT_CHANCE;
        }
        float bonus = (ratio - 1.0f) * 0.30f;
        return Math.min(MAX_HIT_CHANCE, EQUAL_STAT_HIT_CHANCE + bonus);
    }

    public static int computeMitigatedDamage(float rawDamage, int targetDefense) {
        if (rawDamage <= 0.0f) {
            return 0;
        }
        float factor = DEFENSE_MITIGATION_CONSTANT / (DEFENSE_MITIGATION_CONSTANT + Math.max(0, targetDefense));
        return Math.max(1, Math.round(rawDamage * factor));
    }

    public static Outcome resolve(
            CombatStats attacker,
            CombatStats defender,
            float skillDamageMultiplier,
            Random random
    ) {
        float hitChance = computeHitChance(attacker.accuracy(), defender.evasion());
        if (hitChance <= 0.0f || random.nextFloat() >= hitChance) {
            return new Outcome(false, false, 0, hitChance);
        }

        float raw = attacker.attack() * Math.max(0.1f, skillDamageMultiplier);
        boolean critical = attacker.critRate() > 0.0f && random.nextFloat() < attacker.critRate();
        if (critical) {
            raw *= attacker.critMultiplier();
        }
        int finalDamage = computeMitigatedDamage(raw, defender.defense());
        return new Outcome(true, critical, finalDamage, hitChance);
    }
}
