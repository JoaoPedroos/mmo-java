package com.mmo.client.hud;

/**
 * Metadados puramente visuais das skills para a Hotbar (nome curto, cor de raridade e cooldown visual).
 * Todo dano, desbloqueio e validacao real continuam 100% no mmo-server.
 */
public final class ClientSkillMeta {

    public record SkillVisual(
            short skillId,
            String shortLabel,
            String rarityLabel,
            float cooldownSeconds,
            float r,
            float g,
            float b
    ) {
    }

    private static final SkillVisual DEFAULT_UNKNOWN =
            new SkillVisual((short) -1, "SKILL", "RARA", 3.0f, 0.70f, 0.75f, 0.85f);

    private static final SkillVisual[] KNOWN = {
            new SkillVisual((short) 0, "BASICO", "COMUM", 0.7f, 0.82f, 0.86f, 0.90f),
            new SkillVisual((short) 1, "PESADO", "COMUM", 3.0f, 0.76f, 0.86f, 0.94f),
            new SkillVisual((short) 2, "INVEST", "INCOMUM", 2.5f, 0.28f, 0.84f, 0.45f),
            new SkillVisual((short) 3, "BIGORN", "RARA", 5.0f, 0.25f, 0.62f, 0.98f),
            new SkillVisual((short) 4, "CHAMAS", "EPICA", 7.0f, 0.74f, 0.34f, 0.96f),
            new SkillVisual((short) 5, "LEND.!", "MITICA", 12.0f, 0.98f, 0.74f, 0.16f)
    };

    private ClientSkillMeta() {
    }

    public static SkillVisual of(short skillId) {
        if (skillId >= 0 && skillId < KNOWN.length) {
            return KNOWN[skillId];
        }
        return DEFAULT_UNKNOWN;
    }
}
