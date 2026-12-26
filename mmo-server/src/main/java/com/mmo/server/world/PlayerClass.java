package com.mmo.server.world;

import java.util.Locale;

/**
 * Sistema de Classes evoluiveis (inspirado em Overgeared / MIR4).
 * Cada classe oferece um papel real na economia e combate do servidor.
 */
public enum PlayerClass {
    APRENDIZ("Aprendiz", 0.0f, 0, 0, 0.0f, 0, 0, 0, 0.0f),
    GUERREIRO("Guerreiro", 0.20f, 30, 0, 0.0f, 25, 80, 60, 0.03f),
    ARCANISTA("Arcanista", 0.28f, 15, 0, 0.0f, 10, 140, 40, 0.07f),
    MINERADOR("Minerador", 0.0f, 10, 2, 0.0f, 15, 50, 60, 0.02f),
    FERREIRO("Ferreiro", 0.05f, 10, 1, 0.15f, 20, 70, 50, 0.04f),
    FERREIRO_LENDARIO("Ferreiro Lendario", 0.25f, 50, 2, 0.20f, 40, 180, 140, 0.08f);

    private final String displayName;
    private final float damageBonusMultiplier;
    private final int bonusMaxHp;
    private final int bonusOreYield;
    private final float refineSuccessBonus;
    private final int bonusDefense;
    private final int bonusAccuracy;
    private final int bonusEvasion;
    private final float bonusCritRate;

    PlayerClass(
            String displayName,
            float damageBonusMultiplier,
            int bonusMaxHp,
            int bonusOreYield,
            float refineSuccessBonus,
            int bonusDefense,
            int bonusAccuracy,
            int bonusEvasion,
            float bonusCritRate
    ) {
        this.displayName = displayName;
        this.damageBonusMultiplier = damageBonusMultiplier;
        this.bonusMaxHp = bonusMaxHp;
        this.bonusOreYield = bonusOreYield;
        this.refineSuccessBonus = refineSuccessBonus;
        this.bonusDefense = bonusDefense;
        this.bonusAccuracy = bonusAccuracy;
        this.bonusEvasion = bonusEvasion;
        this.bonusCritRate = bonusCritRate;
    }

    public String displayName() {
        return displayName;
    }

    public float damageBonusMultiplier() {
        return damageBonusMultiplier;
    }

    public int bonusMaxHp() {
        return bonusMaxHp;
    }

    public int bonusOreYield() {
        return bonusOreYield;
    }

    public float refineSuccessBonus() {
        return refineSuccessBonus;
    }

    public int bonusDefense() {
        return bonusDefense;
    }

    public int bonusAccuracy() {
        return bonusAccuracy;
    }

    public int bonusEvasion() {
        return bonusEvasion;
    }

    public float bonusCritRate() {
        return bonusCritRate;
    }

    public boolean canForgeWeapons() {
        return this == FERREIRO || this == FERREIRO_LENDARIO;
    }

    public static PlayerClass parseCommandArg(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT)
                .replace("á", "a").replace("é", "e").replace("í", "i")
                .replace("ó", "o").replace("ú", "u").replace("ç", "c");
        return switch (norm) {
            case "aprendiz" -> APRENDIZ;
            case "guerreiro", "warrior" -> GUERREIRO;
            case "arcanista", "mago", "mage" -> ARCANISTA;
            case "minerador", "miner" -> MINERADOR;
            case "ferreiro", "blacksmith", "smith" -> FERREIRO;
            case "lendario", "ferreiro_lendario", "overgeared" -> FERREIRO_LENDARIO;
            default -> null;
        };
    }
}
