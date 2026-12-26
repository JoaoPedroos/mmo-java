package com.mmo.server.world;

import com.mmo.server.config.SkillCatalog;
import com.mmo.server.config.SkillCatalogLoader;
import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfigLoader;
import com.mmo.server.persistence.JsonPlayerRepository;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.protocol.Packet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes da Sprint 10: evolucao de classes (Overgeared), forja de armas com UUID unico,
 * mercado atomico de Aco Sombrio entre jogadores (anti-duplicacao/anti-self-buy) e persistencia.
 */
class ClassForgeAndMarketTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldEvolveClassesApplyRealBonusesAndEnforceSecretClassRequirements() throws Exception {
        WorldConfig config = WorldConfigLoader.loadDefault();
        GameWorld world = new GameWorld(config, new Random(13L));

        UUID sessionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        RecordingSender sender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(sessionId, playerId, 1, "Grid", EntityState.ACTIVE, sender));
        world.tick();

        PlayerEntity player = world.findPlayerById(playerId);
        assertNotNull(player);
        assertEquals(PlayerClass.APRENDIZ, player.playerClass());
        assertEquals(200, player.maxHp());
        assertEquals(25, world.computePlayerTotalAttackDamage(player));

        // 1. Troca para GUERREIRO (+20% dano = 30, +30 HP Max = 230)
        world.enqueue(new ServerCommand.Chat(sessionId, "/classe guerreiro"));
        world.tick();
        assertEquals(PlayerClass.GUERREIRO, player.playerClass());
        assertEquals(230, player.maxHp());
        assertEquals(30, world.computePlayerTotalAttackDamage(player));

        // 2. Troca para MINERADOR (+2 Aco extra por coleta -> 2 + 2 = 4)
        world.enqueue(new ServerCommand.Chat(sessionId, "/classe minerador"));
        world.tick();
        assertEquals(PlayerClass.MINERADOR, player.playerClass());

        UUID oreId = UUID.fromString("00000000-0000-4000-8000-000000000301");
        WorldObjectEntity ore = world.findWorldObjectById(oreId);
        player.setPosition(ore.x() + 1.0f, 0.0f, ore.z(), 0.0f);
        world.enqueue(new ServerCommand.Interact(sessionId, oreId));
        world.tick();
        assertEquals(4, player.oreBalance(), "Minerador deve coletar 2 base + 2 bonus de classe = 4 Aco");

        // 3. ARCANISTA exige Combate Nv.2 ou 1 Skill Despertada (bloqueado no Nv.1 sem skill extra)
        world.enqueue(new ServerCommand.Chat(sessionId, "/classe arcanista"));
        world.tick();
        assertEquals(PlayerClass.MINERADOR, player.playerClass());

        // 4. Tentar virar FERREIRO_LENDARIO sem requisitos deve ser bloqueado
        world.enqueue(new ServerCommand.Chat(sessionId, "/classe lendario"));
        world.tick();
        assertEquals(PlayerClass.MINERADOR, player.playerClass());

        // 5. Com skill Mitica (id 5), desbloqueia tanto ARCANISTA (+28% dano, +15 HP) quanto FERREIRO_LENDARIO!
        player.unlockSkill((short) 5);
        world.enqueue(new ServerCommand.Chat(sessionId, "/classe arcanista"));
        world.tick();
        assertEquals(PlayerClass.ARCANISTA, player.playerClass());
        assertEquals(215, player.maxHp());
        assertEquals(32, world.computePlayerTotalAttackDamage(player));

        world.enqueue(new ServerCommand.Chat(sessionId, "/classe lendario"));
        world.tick();
        assertEquals(PlayerClass.FERREIRO_LENDARIO, player.playerClass());
        assertEquals(250, player.maxHp());
        assertTrue(player.playerClass().canForgeWeapons());
    }

    @Test
    void shouldForgeWeaponWithUniqueUuidAndTradeAtomicallyOnMarketplaceWithoutExploits() throws Exception {
        WorldConfig config = WorldConfigLoader.loadDefault();
        GameWorld world = new GameWorld(config, new Random(21L));

        UUID smithSession = UUID.randomUUID();
        UUID smithId = UUID.randomUUID();
        RecordingSender smithSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(smithSession, smithId, 1, "FerreiroGrid", EntityState.ACTIVE, smithSender));

        UUID buyerSession = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        RecordingSender buyerSender = new RecordingSender();
        world.enqueue(new ServerCommand.Login(buyerSession, buyerId, 1, "Comprador", EntityState.ACTIVE, buyerSender));
        world.tick();

        PlayerEntity smith = world.findPlayerById(smithId);
        PlayerEntity buyer = world.findPlayerById(buyerId);
        assertNotNull(smith);
        assertNotNull(buyer);

        // Nao-ferreiro nao pode usar /forjar
        world.enqueue(new ServerCommand.Chat(buyerSession, "/forjar"));
        world.tick();
        assertNull(buyer.stashedForgedWeapon());

        // Ferreiro junta Aco, vira FERREIRO e forja uma arma com UUID global unico
        smith.addOre(12);
        world.enqueue(new ServerCommand.Chat(smithSession, "/classe ferreiro"));
        world.enqueue(new ServerCommand.Chat(smithSession, "/forjar"));
        world.tick();

        assertEquals(PlayerClass.FERREIRO, smith.playerClass());
        assertEquals(4, smith.oreBalance(), "Forjar deve custar 8 Aco Sombrio (12 - 8 = 4)");
        ForgedWeapon forged = smith.stashedForgedWeapon();
        assertNotNull(forged);
        assertNotNull(forged.itemId());
        assertTrue(forged.sealable());
        assertTrue(forged.bonusAttack() >= 4);

        // Nivel minimo de venda no Mercado (Nv.2): jogador Nv.1 deve ser bloqueado!
        world.enqueue(new ServerCommand.Chat(smithSession, "/vender 15"));
        world.tick();
        assertNotNull(smith.stashedForgedWeapon(), "Jogador Nv.1 nao pode vender no Mercado");
        assertTrue(world.marketListingsSnapshot().isEmpty());

        // Apos atingir Nv.2 (ex: 6 minerios / Mineracao Nv.2), venda no Mercado e liberada
        smith.recordMining(6, 6);
        assertEquals(2, smith.miningLevel());

        // Coloca a arma a venda no Mercado por 15 Aco Sombrio
        world.enqueue(new ServerCommand.Chat(smithSession, "/vender 15"));
        world.tick();

        assertNull(smith.stashedForgedWeapon(), "Arma deve sair da mochila atomicamente ao listar");
        assertEquals(1, world.marketListingsSnapshot().size());
        MarketListing listing = world.marketListingsSnapshot().get(0);
        assertEquals(1, listing.listingId());
        assertEquals(forged.itemId(), listing.weapon().itemId());

        // /mercado retorna sync estruturado com nivel minimo e itens listados
        buyerSender.sent.clear();
        world.enqueue(new ServerCommand.Chat(buyerSession, "/mercado"));
        world.tick();
        assertTrue(buyerSender.sent.stream().anyMatch(p ->
                p instanceof Packet.ChatMessage c && c.message().contains("[MERCADO_SYNC]")));
        assertTrue(buyerSender.sent.stream().anyMatch(p ->
                p instanceof Packet.ChatMessage c && c.message().contains("[MERCADO] #1")));

        // Anti-dupe: tentar vender novamente com mochila vazia nao cria 2o anuncio
        world.enqueue(new ServerCommand.Chat(smithSession, "/vender 15"));
        world.tick();
        assertEquals(1, world.marketListingsSnapshot().size());

        // Anti-self-buy: vendedor nao pode comprar o proprio anuncio
        smith.addOre(50);
        world.enqueue(new ServerCommand.Chat(smithSession, "/comprar 1"));
        world.tick();
        assertEquals(1, world.marketListingsSnapshot().size());

        // Anti-saldo-insuficiente: comprador com 5 Aco e rejeitado
        buyer.addOre(5);
        world.enqueue(new ServerCommand.Chat(buyerSession, "/comprar 1"));
        world.tick();
        assertEquals(1, world.marketListingsSnapshot().size());
        assertNull(buyer.equippedForgedWeapon());

        // Compra legitima: debita 15 do comprador, entrega arma com mesmo UUID e credita +15 ao vendedor
        int smithOreBefore = smith.oreBalance();
        buyer.addOre(15); // Total: 20 Aco
        world.enqueue(new ServerCommand.Chat(buyerSession, "/comprar 1"));
        world.tick();

        assertTrue(world.marketListingsSnapshot().isEmpty(), "Anuncio deve ser removido atomicamente apos venda");
        assertEquals(5, buyer.oreBalance());
        assertNotNull(buyer.equippedForgedWeapon());
        assertEquals(forged.itemId(), buyer.equippedForgedWeapon().itemId());
        assertTrue(world.computePlayerTotalAttackDamage(buyer) >= 25 + forged.bonusAttack());
        assertEquals(smithOreBefore + 15, smith.oreBalance(), "Vendedor deve receber o Aco Sombrio da venda");

        // Tentativa de comprar o mesmo anuncio #1 novamente falha
        world.enqueue(new ServerCommand.Chat(buyerSession, "/comprar 1"));
        world.tick();
        assertEquals(5, buyer.oreBalance());
    }

    @Test
    void shouldPersistClassAndForgedWeaponAcrossServerRestart() throws Exception {
        WorldConfig config = WorldConfigLoader.loadDefault();
        SkillCatalog skills = SkillCatalogLoader.loadDefault();

        UUID expectedItemId;
        try (JsonPlayerRepository repo = new JsonPlayerRepository(tempDir)) {
            GameWorld world1 = new GameWorld(config, skills, new Random(33L), repo);
            UUID s1 = UUID.randomUUID();
            RecordingSender sender1 = new RecordingSender();
            world1.enqueue(new ServerCommand.Login(s1, null, 1, "MestreForja", EntityState.ACTIVE, sender1));
            world1.tick();

            PlayerEntity p1 = world1.findPlayerBySession(s1);
            p1.addOre(20);
            world1.enqueue(new ServerCommand.Chat(s1, "/classe ferreiro"));
            world1.enqueue(new ServerCommand.Chat(s1, "/forjar"));
            world1.enqueue(new ServerCommand.Chat(s1, "/equipar"));
            world1.tick();

            assertNotNull(p1.equippedForgedWeapon());
            expectedItemId = p1.equippedForgedWeapon().itemId();

            world1.enqueue(new ServerCommand.Disconnect(s1));
            world1.tick();
            repo.awaitPendingSaves();

            GameWorld world2 = new GameWorld(config, skills, new Random(44L), repo);
            UUID s2 = UUID.randomUUID();
            RecordingSender sender2 = new RecordingSender();
            world2.enqueue(new ServerCommand.Login(s2, null, 1, "MestreForja", EntityState.ACTIVE, sender2));
            world2.tick();

            PlayerEntity restored = world2.findPlayerBySession(s2);
            assertNotNull(restored);
            assertEquals(PlayerClass.FERREIRO, restored.playerClass());
            assertNotNull(restored.equippedForgedWeapon());
            assertEquals(expectedItemId, restored.equippedForgedWeapon().itemId());
        }
    }

    private static final class RecordingSender implements SessionSender {
        final List<Packet> sent = new ArrayList<>();

        @Override
        public void send(Packet packet) {
            sent.add(packet);
        }

        @Override
        public void close() {
        }
    }
}
