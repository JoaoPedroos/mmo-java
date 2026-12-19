package com.mmo.server.world;

import java.util.Objects;
import java.util.UUID;

/**
 * Anuncio ativo no Mercado Global entre jogadores (moeda: Aco Sombrio).
 */
public record MarketListing(
        int listingId,
        UUID sellerId,
        String sellerName,
        ForgedWeapon weapon,
        int priceOre
) {
    public MarketListing {
        if (listingId <= 0) {
            throw new IllegalArgumentException("listingId deve ser > 0");
        }
        Objects.requireNonNull(sellerId, "sellerId");
        if (sellerName == null || sellerName.isBlank()) {
            throw new IllegalArgumentException("sellerName obrigatorio");
        }
        Objects.requireNonNull(weapon, "weapon");
        if (priceOre <= 0) {
            throw new IllegalArgumentException("priceOre deve ser > 0");
        }
    }
}
