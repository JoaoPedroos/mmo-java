package com.mmo.client.hud;

import com.mmo.client.world.AutoCombatController;
import com.mmo.client.world.ClientWorldState;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes headless (sem OpenGL/GLFW) cobrindo Combate Automatico (tecla B) e estado visual da HUD.
 */
class AutoCombatAndHudTest {

    private static ClientWorldState worldWithPlayerAndGoblin(UUID playerId, UUID goblinId, float goblinX, float goblinZ) {
        ClientWorldState world = new ClientWorldState();
        world.setLocalPlayerName("Heroi");
        world.applyPacket(new Packet.LoginSuccess(playerId, 0.0f, 0.0f, 0.0f, 0.0f, 1L));
        world.applyPacket(new Packet.EntitySpawn(
                goblinId,
                EntityType.MONSTER,
                "Goblin Explorador",
                goblinX,
                0.0f,
                goblinZ,
                0.0f,
                EntityState.ACTIVE
        ));
        return world;
    }

    @Test
    void shouldStayIdleWhenAutoCombatDisabled() {
        UUID playerId = UUID.randomUUID();
        UUID goblinId = UUID.randomUUID();
        ClientWorldState world = worldWithPlayerAndGoblin(playerId, goblinId, 1.5f, 0.0f);
        AutoCombatController auto = new AutoCombatController();
        HudState hud = new HudState();

        assertFalse(auto.isEnabled());
        assertNull(auto.computeMoveRequest(world));
        assertNull(auto.computeAttackRequest(world, hud));
    }

    @Test
    void shouldChaseDistantMonsterAndHoldAttackUntilInRange() {
        UUID playerId = UUID.randomUUID();
        UUID goblinId = UUID.randomUUID();
        ClientWorldState world = worldWithPlayerAndGoblin(playerId, goblinId, 10.0f, 0.0f);
        AutoCombatController auto = new AutoCombatController();
        HudState hud = new HudState();

        assertTrue(auto.toggle());
        Packet.MoveRequest move = auto.computeMoveRequest(world);
        assertNotNull(move, "Deve gerar passo de perseguicao quando o monstro esta fora do alcance melee");
        assertTrue(Float.isFinite(move.targetX()) && Float.isFinite(move.targetZ()));
        assertTrue(move.targetX() > 0.0f && move.targetX() < 10.0f, "Passo deve aproximar o jogador do Goblin no eixo X");
        assertEquals(0.0f, move.targetZ(), 0.001f);
        assertNull(auto.computeAttackRequest(world, hud), "Nao deve enviar ATTACK_REQUEST fora de alcance");
    }

    @Test
    void shouldRotateHighestUnlockedReadySkillAndFallbackOnCooldown() {
        UUID playerId = UUID.randomUUID();
        UUID goblinId = UUID.randomUUID();
        ClientWorldState world = worldWithPlayerAndGoblin(playerId, goblinId, 1.5f, 0.0f);
        world.applyPacket(new Packet.PlayerProgression(
                1,
                12,
                2,
                35,
                20,
                3,
                29,
                List.of((short) 0, (short) 2, (short) 5)
        ));

        AutoCombatController auto = new AutoCombatController();
        HudState hud = new HudState();
        auto.toggle();

        assertNull(auto.computeMoveRequest(world), "Dentro do alcance melee nao precisa enviar MOVE_REQUEST");

        Packet.AttackRequest first = auto.computeAttackRequest(world, hud);
        assertNotNull(first);
        assertEquals(goblinId, first.targetEntityId());
        assertEquals((short) 5, first.skillId(), "Deve priorizar a skill despertada de maior raridade pronta");

        hud.triggerSkillCooldown((short) 5);
        assertFalse(hud.isSkillReady((short) 5));
        assertTrue(hud.skillCooldownRatio((short) 5) > 0.99f);

        Packet.AttackRequest second = auto.computeAttackRequest(world, hud);
        assertNotNull(second);
        assertEquals((short) 2, second.skillId(), "Com skill 5 em cooldown, deve usar a proxima skill pronta (2)");

        hud.triggerSkillCooldown((short) 2);
        Packet.AttackRequest fallback = auto.computeAttackRequest(world, hud);
        assertNotNull(fallback);
        assertEquals((short) 0, fallback.skillId(), "Com skills especiais em cooldown, deve cair para ataque basico (0)");

        // Cooldowns devem decair e ignorar deltaTime invalido (NaN/negativo)
        hud.update(Float.NaN);
        hud.update(-5.0f);
        assertFalse(hud.isSkillReady((short) 5));

        hud.update(13.0f);
        assertTrue(hud.isSkillReady((short) 5));
        assertEquals(0.0f, hud.skillCooldownRatio((short) 5), 0.0001f);
        assertEquals((short) 5, auto.computeAttackRequest(world, hud).skillId());
    }

    @Test
    void shouldDisableAutoCombatCleanlyOnManualOverride() {
        UUID playerId = UUID.randomUUID();
        UUID goblinId = UUID.randomUUID();
        ClientWorldState world = worldWithPlayerAndGoblin(playerId, goblinId, 1.5f, 0.0f);
        AutoCombatController auto = new AutoCombatController();
        HudState hud = new HudState();

        auto.toggle();
        assertTrue(auto.isEnabled());
        assertNotNull(auto.computeAttackRequest(world, hud));

        auto.disable();
        assertFalse(auto.isEnabled());
        assertNull(auto.computeMoveRequest(world));
        assertNull(auto.computeAttackRequest(world, hud));
    }

    @Test
    void shouldClassifySanitizeAndCapHudLogAndDecayAwakenBanner() {
        HudState hud = new HudState();

        hud.recordServerMessage("Sistema", "Bem-vindo! Ação de mineração iniciada.");
        hud.recordServerMessage("Sistema", "[MINERACAO] Você obteve +2 Aço Sombrio!");
        hud.recordServerMessage("Sistema", "[FERREIRO] Arma refinada com sucesso (+1)!");
        hud.recordServerMessage("Joao", "Olá pessoal, alguém no boss?");
        hud.recordServerMessage("Sistema", "[DESPERTAR MITICO] Lâmina do Ferreiro Lendário!");
        hud.recordServerMessage("Sistema", "Linha 6");
        hud.recordServerMessage("Sistema", "Linha 7 deve expulsar a linha 1");

        assertEquals(HudState.MAX_LOG_ENTRIES, hud.logEntries().size(), "Log da HUD deve respeitar limite fixo");
        assertEquals(HudState.LogKind.MINING, hud.logEntries().get(0).kind());
        assertEquals(HudState.LogKind.BLACKSMITH, hud.logEntries().get(1).kind());
        assertEquals(HudState.LogKind.CHAT, hud.logEntries().get(2).kind());
        assertEquals(HudState.LogKind.AWAKEN, hud.logEntries().get(3).kind());

        // Todos os textos sanitizados devem ser ASCII imprimivel (32..126) para o STBEasyFont
        for (HudState.LogEntry entry : hud.logEntries()) {
            for (int i = 0; i < entry.text().length(); i++) {
                char c = entry.text().charAt(i);
                assertTrue(c >= 32 && c <= 126, "Caractere fora da faixa ASCII imprimivel: " + (int) c);
            }
        }
        assertTrue(hud.logEntries().get(0).text().contains("Voce obteve +2 Aco Sombrio!"));

        assertTrue(hud.hasActiveBanner(), "Despertar de skill deve ativar banner temporario");
        assertTrue(hud.bannerText().contains("Lamina do Ferreiro Lendario!"));

        hud.update(2.0f);
        assertTrue(hud.hasActiveBanner());
        hud.update(2.5f);
        assertFalse(hud.hasActiveBanner(), "Banner deve desaparecer apos 4 segundos");
    }

    @Test
    void shouldAnimateAndExpireFloatingDamagePopupsAndBossBanner() {
        HudState hud = new HudState();
        hud.spawnFloatingText(10.0f, 1.8f, -10.0f, "-105!", 1.0f, 0.86f, 0.22f);
        assertEquals(1, hud.floatingTexts().size());

        float startY = hud.floatingTexts().get(0).currentWorldY();
        hud.update(0.5f);
        assertEquals(1, hud.floatingTexts().size());
        assertTrue(hud.floatingTexts().get(0).currentWorldY() > startY, "Numero de dano deve subir com o tempo");
        assertTrue(hud.floatingTexts().get(0).alpha() < 1.0f);

        hud.update(0.8f);
        assertTrue(hud.floatingTexts().isEmpty(), "Numero flutuante deve expirar apos ~1.1s");

        hud.recordServerMessage("Sistema", "[WORLD BOSS] Rei Goblin derrotado! Abra o Bau [E]!");
        assertTrue(hud.hasActiveBanner(), "Aviso de World Boss deve ativar banner na HUD");
    }

    @Test
    void shouldAutoHealWhenLowHpAndRespectHealCooldown() {
        UUID playerId = UUID.randomUUID();
        UUID goblinId = UUID.randomUUID();
        ClientWorldState world = worldWithPlayerAndGoblin(playerId, goblinId, 2.0f, 0.0f);
        AutoCombatController auto = new AutoCombatController();
        HudState hud = new HudState();
        auto.toggle();

        world.applyPacket(new Packet.EntityVitals(playerId, 160, 200)); // 80% HP
        assertNull(auto.computeHealRequest(world, hud), "Acima de 55% HP nao deve acionar pocao");

        world.applyPacket(new Packet.EntityVitals(playerId, 90, 200)); // 45% HP
        Packet.InteractRequest healReq = auto.computeHealRequest(world, hud);
        assertNotNull(healReq);
        assertEquals(playerId, healReq.targetEntityId());

        // Mensagem [CURA] do servidor dispara cooldown visual de 8s na HUD
        hud.recordServerMessage("Sistema", "[CURA] Pocao de Vida! +80 HP (170/200)");
        assertFalse(hud.isHealReady());
        assertNull(auto.computeHealRequest(world, hud), "Em cooldown nao deve reenviar pocao");

        hud.update(8.5f);
        assertTrue(hud.isHealReady());
        assertNotNull(auto.computeHealRequest(world, hud));
    }

    @Test
    void shouldTrackPlayerClassBadgeAndChatInputState() {
        HudState hud = new HudState();
        assertEquals("APRENDIZ", hud.playerClassLabel());

        hud.recordServerMessage("Sistema", "[CLASSE] Agora voce e Ferreiro Lendario! (HP Max: 250)");
        assertEquals("FERREIRO LENDARIO", hud.playerClassLabel());

        hud.recordServerMessage("Sistema", "[SAVE] Guerreiro Nv.3 | Arma +2 | Aco:10 | Skills:2");
        assertEquals("GUERREIRO", hud.playerClassLabel());

        hud.setChatInput(true, "/forjar ação");
        assertTrue(hud.isChatActive());
        assertEquals("/forjar acao", hud.chatInputText());
    }
}
