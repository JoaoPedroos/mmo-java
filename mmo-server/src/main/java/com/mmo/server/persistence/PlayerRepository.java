package com.mmo.server.persistence;

import java.util.Optional;

/**
 * Contrato de persistencia assincrona de personagens do mmo-server.
 * Toda gravacao ocorre fora do loop de 20 ticks/s.
 */
public interface PlayerRepository extends AutoCloseable {

    Optional<PlayerSaveData> loadByName(String playerName);

    void saveAsync(PlayerSaveData snapshot);

    @Override
    void close();

    static PlayerRepository noOp() {
        return new PlayerRepository() {
            @Override
            public Optional<PlayerSaveData> loadByName(String playerName) {
                return Optional.empty();
            }

            @Override
            public void saveAsync(PlayerSaveData snapshot) {
            }

            @Override
            public void close() {
            }
        };
    }
}
