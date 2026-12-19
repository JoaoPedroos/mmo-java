package com.mmo.client.hud;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes headless (sem OpenGL/GLFW) dos Modais clicaveis [C] Classes, [I] Forja e [M] Mercado.
 */
class HudModalManagerTest {

    private static final int W = 1280;
    private static final int H = 720;

    @Test
    void shouldToggleModalsClickClassAndAdjustForgeSellPrice() {
        HudModalManager mgr = new HudModalManager();
        assertEquals(HudModalManager.ModalType.NONE, mgr.activeModal());

        // 1. Abrir Modal de Classes via tecla C
        assertEquals("/classe", mgr.toggleModal(HudModalManager.ModalType.CLASSES));
        assertEquals(HudModalManager.ModalType.CLASSES, mgr.activeModal());

        // Clicar no botao "ESCOLHER" de Guerreiro gera "/classe guerreiro"
        HudModalManager.UiButton warriorBtn = findButtonByAction(mgr.buildButtons(W, H), "CMD:/classe guerreiro");
        assertNotNull(warriorBtn);
        String cmd = mgr.handleClick(warriorBtn.x() + 10f, warriorBtn.y() + 10f, W, H);
        assertEquals("/classe guerreiro", cmd);

        // 2. Trocar para Modal de Forja & Mochila clicando no botao rapido [I] FORJA
        HudModalManager.UiButton forgeQuickBtn = findButtonByAction(mgr.buildButtons(W, H), "OPEN:FORGE");
        assertNotNull(forgeQuickBtn);
        assertEquals("/status", mgr.handleClick(forgeQuickBtn.x() + 5f, forgeQuickBtn.y() + 5f, W, H));
        assertEquals(HudModalManager.ModalType.FORGE, mgr.activeModal());

        // Sincronizacao [MOCHILA] atualiza estado visual e nivel minimo de venda
        mgr.onServerMessage("[MOCHILA] Equip:RARA Machado Temperado (+10) | Mochila:EPICA Lamina (+18) | MinVendaNv:2");
        assertEquals("RARA Machado Temperado (+10)", mgr.equippedWeaponText());
        assertEquals("EPICA Lamina (+18)", mgr.stashedWeaponText());
        assertEquals(2, mgr.minMarketSellLevel());

        // Ajustar preco +5 (15 -> 20) e clicar em VENDER
        HudModalManager.UiButton plusBtn = findButtonByAction(mgr.buildButtons(W, H), "PRICE:+5");
        assertNotNull(plusBtn);
        assertNull(mgr.handleClick(plusBtn.x() + 5f, plusBtn.y() + 5f, W, H));
        assertEquals(20, mgr.sellPriceOre());

        HudModalManager.UiButton sellBtn = findButtonByAction(mgr.buildButtons(W, H), "SELL");
        assertNotNull(sellBtn);
        assertEquals("/vender 20", mgr.handleClick(sellBtn.x() + 10f, sellBtn.y() + 10f, W, H));
    }

    @Test
    void shouldSyncMarketListingsClickBuyAndCloseModalWithX() {
        HudModalManager mgr = new HudModalManager();
        assertEquals("/mercado", mgr.toggleModal(HudModalManager.ModalType.MARKET));

        mgr.onServerMessage("[MERCADO_SYNC] Total:1 | MinVendaNv:2");
        mgr.onServerMessage("[MERCADO] #7 [LENDARIA] Espada de Pagma (+30 ATK) | 45 Aco | Vend: FerreiroGrid");

        assertEquals(1, mgr.marketItems().size());
        HudModalManager.MarketItem item = mgr.marketItems().get(0);
        assertEquals(7, item.id());
        assertEquals("LENDARIA", item.rarity());
        assertEquals("Espada de Pagma", item.name());
        assertEquals(30, item.bonusAtk());
        assertEquals(45, item.priceOre());
        assertEquals("FerreiroGrid", item.sellerName());

        HudModalManager.UiButton buyBtn = findButtonByAction(mgr.buildButtons(W, H), "CMD:/comprar 7");
        assertNotNull(buyBtn);
        assertEquals("/comprar 7", mgr.handleClick(buyBtn.x() + 10f, buyBtn.y() + 10f, W, H));

        // Fechar modal clicando no botao [X]
        HudModalManager.UiButton closeBtn = findButtonByAction(mgr.buildButtons(W, H), "CLOSE");
        assertNotNull(closeBtn);
        assertNull(mgr.handleClick(closeBtn.x() + 5f, closeBtn.y() + 5f, W, H));
        assertFalse(mgr.isOpen());
    }

    private static HudModalManager.UiButton findButtonByAction(List<HudModalManager.UiButton> buttons, String action) {
        for (HudModalManager.UiButton b : buttons) {
            if (action.equals(b.actionId())) {
                return b;
            }
        }
        return null;
    }
}
