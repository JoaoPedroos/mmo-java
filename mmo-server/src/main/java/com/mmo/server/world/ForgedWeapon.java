package com.mmo.server.world;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Objects;
import java.util.UUID;

/**
 * Equipamento forjado por um jogador Ferreiro com UUID global unico
 * (preparado para comercio no mercado e futuro modelo Seal/Unseal Web3).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ForgedWeapon(
        UUID itemId,
        String name,
        String rarity,
        int bonusAttack,
        String crafterName,
        boolean sealable
) {
    public ForgedWeapon {
        Objects.requireNonNull(itemId, "itemId");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name obrigatorio em ForgedWeapon");
        }
        if (rarity == null || rarity.isBlank()) {
            rarity = "COMUM";
        }
        bonusAttack = Math.max(1, bonusAttack);
        if (crafterName == null || crafterName.isBlank()) {
            crafterName = "Ferreiro";
        }
    }
}
