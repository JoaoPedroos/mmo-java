package com.mmo.server.world;

/**
 * Ficha de atributos base de combate autoritativa (jogadores e monstros).
 * Base de todo calculo de acerto/esquiva (ACC vs EVA), mitigacao (DEF) e critico (CRIT).
 */
public record CombatStats(
        int attack,
        int defense,
        int accuracy,
        int evasion,
        float critRate,
        float critMultiplier
) {
    public static final float DEFAULT_CRIT_MULTIPLIER = 1.75f;

    public CombatStats {
        attack = Math.max(0, attack);
        defense = Math.max(0, defense);
        accuracy = Math.max(0, accuracy);
        evasion = Math.max(0, evasion);
        critRate = Math.max(0.0f, Math.min(1.0f, critRate));
        if (!Float.isFinite(critMultiplier) || critMultiplier < 1.0f) {
            critMultiplier = DEFAULT_CRIT_MULTIPLIER;
        }
    }
}
