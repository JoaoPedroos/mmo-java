package com.mmo.client.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Controlador puramente visual e headless (testavel sem OpenGL) dos Modais clicaveis
 * de MMORPG: [C] Classes, [I] Forja & Mochila e [M] Mercado Global.
 *
 * Toda validacao real (nivel minimo de venda, saldo de Aco Sombrio, requisitos de classe,
 * forja e compra atomica) continua 100% autoritativa no mmo-server.
 */
public final class HudModalManager {

    public enum ModalType {
        NONE,
        CLASSES,
        FORGE,
        MARKET
    }

    public record MarketItem(
            int id,
            String rarity,
            String name,
            int bonusAtk,
            int priceOre,
            String sellerName
    ) {
    }

    public record UiButton(
            float x,
            float y,
            float w,
            float h,
            String label,
            String actionId
    ) {
        public boolean contains(float mx, float my) {
            return mx >= x && mx <= (x + w) && my >= y && my <= (y + h);
        }
    }

    private static final Pattern MARKET_LINE_PATTERN = Pattern.compile(
            "\\[MERCADO]\\s+#(\\d+)\\s+\\[([^\\]]+)]\\s+(.+?)\\s+\\(\\+(\\d+)\\s+ATK\\)\\s*\\|\\s*(\\d+)\\s+Aco\\s*\\|\\s*Vend:\\s*(.+)"
    );

    public static final float MODAL_W = 590f;
    public static final float MODAL_H = 428f;
    public static final int QUICK_BUTTON_COUNT = 5;

    private ModalType activeModal = ModalType.NONE;
    private final List<MarketItem> marketItems = new ArrayList<>();
    private final List<UiButton> frameButtons = new ArrayList<>();

    private String equippedWeaponText = "Nenhuma";
    private String stashedWeaponText = "Vazia";
    private int minMarketSellLevel = 2;
    private int sellPriceOre = 15;

    public ModalType activeModal() {
        return activeModal;
    }

    public boolean isOpen() {
        return activeModal != ModalType.NONE;
    }

    public void close() {
        this.activeModal = ModalType.NONE;
    }

    /**
     * Alterna um modal. Retorna o comando de sincronizacao inicial (ex: "/mercado" ou "/status")
     * quando o modal e aberto, ou null se foi fechado.
     */
    public String toggleModal(ModalType type) {
        if (type == null || type == ModalType.NONE) {
            this.activeModal = ModalType.NONE;
            return null;
        }
        if (this.activeModal == type) {
            this.activeModal = ModalType.NONE;
            return null;
        }
        this.activeModal = type;
        return switch (type) {
            case MARKET -> "/mercado";
            case FORGE -> "/status";
            case CLASSES -> "/classe";
            case NONE -> null;
        };
    }

    public List<MarketItem> marketItems() {
        return marketItems;
    }

    public String equippedWeaponText() {
        return equippedWeaponText;
    }

    public String stashedWeaponText() {
        return stashedWeaponText;
    }

    public int minMarketSellLevel() {
        return minMarketSellLevel;
    }

    public int sellPriceOre() {
        return sellPriceOre;
    }

    public void adjustSellPrice(int delta) {
        this.sellPriceOre = Math.max(5, Math.min(500, this.sellPriceOre + delta));
    }

    /**
     * Sincroniza o estado visual dos modais a partir das mensagens autoritativas do servidor.
     */
    public void onServerMessage(String message) {
        if (message == null || message.isBlank()) {
            return;
        }

        if (message.startsWith("[MERCADO_SYNC]")) {
            marketItems.clear();
            int minIdx = message.indexOf("MinVendaNv:");
            if (minIdx >= 0) {
                try {
                    this.minMarketSellLevel = Integer.parseInt(message.substring(minIdx + "MinVendaNv:".length()).trim());
                } catch (NumberFormatException ignored) {
                }
            }
            return;
        }

        if (message.startsWith("[MOCHILA]")) {
            parseBackpackLine(message);
            return;
        }

        if (message.startsWith("[MERCADO] #")) {
            Matcher m = MARKET_LINE_PATTERN.matcher(message);
            if (m.find()) {
                int id = Integer.parseInt(m.group(1));
                String rarity = m.group(2).trim();
                String name = m.group(3).trim();
                int atk = Integer.parseInt(m.group(4));
                int price = Integer.parseInt(m.group(5));
                String seller = m.group(6).trim();

                marketItems.removeIf(item -> item.id() == id);
                marketItems.add(new MarketItem(id, rarity, name, atk, price, seller));
            }
            return;
        }

        if (message.startsWith("[MERCADO] ") && message.contains(" comprou ")) {
            // Compra concluida no servidor: limpa cache local para evitar clique em item ja vendido
            marketItems.clear();
        }
    }

    private void parseBackpackLine(String message) {
        int eqIdx = message.indexOf("Equip:");
        int moIdx = message.indexOf(" | Mochila:");
        int minIdx = message.indexOf(" | MinVendaNv:");
        if (eqIdx >= 0 && moIdx > eqIdx) {
            this.equippedWeaponText = HudState.sanitizeAscii(message.substring(eqIdx + 6, moIdx).trim());
        }
        if (moIdx >= 0) {
            String rawStash = (minIdx > moIdx)
                    ? message.substring(moIdx + 11, minIdx).trim()
                    : message.substring(moIdx + 11).trim();
            this.stashedWeaponText = HudState.sanitizeAscii(rawStash);
        }
        if (minIdx >= 0) {
            try {
                this.minMarketSellLevel = Integer.parseInt(message.substring(minIdx + 14).trim());
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /**
     * Reconstroi a lista de botoes clicaveis para o tamanho de tela atual.
     * Usado tanto pelo HudRenderer (desenho) quanto pelo hit-test de clique do mouse.
     */
    public List<UiButton> buildButtons(int screenWidth, int screenHeight) {
        frameButtons.clear();

        // 5 botoes rapidos estilo AVATARA abaixo do card de status (canto superior esquerdo)
        float qx = 18f;
        float qy = 184f;
        float qh = 28f;
        float qGap = 5f;
        frameButtons.add(new UiButton(qx, qy, 96f, qh, "[C] AVATAR", "OPEN:CLASSES"));
        frameButtons.add(new UiButton(qx + 101f, qy, 88f, qh, "[I] FORJA", "OPEN:FORGE"));
        frameButtons.add(new UiButton(qx + 194f, qy, 102f, qh, "[M] MERCADO", "OPEN:MARKET"));
        frameButtons.add(new UiButton(qx, qy + qh + qGap, 145f, 26f, "[B] AUTO-COMBATE", "LOCAL:AUTO"));
        frameButtons.add(new UiButton(qx + 151f, qy + qh + qGap, 145f, 26f, "[V] CAMERA 3D", "LOCAL:CAM"));

        if (activeModal == ModalType.NONE) {
            return frameButtons;
        }

        float mx = (screenWidth - MODAL_W) * 0.5f;
        float my = (screenHeight - MODAL_H) * 0.5f;

        // Botao [X] fechar no canto superior direito do modal
        frameButtons.add(new UiButton(mx + MODAL_W - 38f, my + 10f, 28f, 26f, "X", "CLOSE"));

        switch (activeModal) {
            case CLASSES -> {
                float rowY = my + 58f;
                float rowH = 70f;
                float btnW = 132f;
                float btnX = mx + MODAL_W - btnW - 22f;
                frameButtons.add(new UiButton(btnX, rowY + 12f, btnW, 34f, "DESPERTAR", "CMD:/classe guerreiro"));
                frameButtons.add(new UiButton(btnX, rowY + rowH + 12f, btnW, 34f, "DESPERTAR", "CMD:/classe arcanista"));
                frameButtons.add(new UiButton(btnX, rowY + rowH * 2 + 12f, btnW, 34f, "DESPERTAR", "CMD:/classe minerador"));
                frameButtons.add(new UiButton(btnX, rowY + rowH * 3 + 12f, btnW, 34f, "DESPERTAR", "CMD:/classe ferreiro"));
                frameButtons.add(new UiButton(btnX, rowY + rowH * 4 + 12f, btnW, 34f, "ASCENDER", "CMD:/classe lendario"));
            }
            case FORGE -> {
                frameButtons.add(new UiButton(mx + 22f, my + 188f, 260f, 44f, "FORJAR ARMA (8 ACO)", "CMD:/forjar"));
                frameButtons.add(new UiButton(mx + 304f, my + 188f, 264f, 44f, "EQUIPAR DA MOCHILA", "CMD:/equipar"));

                frameButtons.add(new UiButton(mx + 22f, my + 292f, 46f, 38f, "-5", "PRICE:-5"));
                frameButtons.add(new UiButton(mx + 188f, my + 292f, 46f, 38f, "+5", "PRICE:+5"));
                frameButtons.add(new UiButton(mx + 248f, my + 292f, 320f, 38f,
                        "VENDER POR " + sellPriceOre + " ACO", "SELL"));
            }
            case MARKET -> {
                frameButtons.add(new UiButton(mx + MODAL_W - 170f, my + 10f, 122f, 26f, "ATUALIZAR", "CMD:/mercado"));
                int maxRows = Math.min(5, marketItems.size());
                float rowY = my + 82f;
                float rowH = 58f;
                for (int i = 0; i < maxRows; i++) {
                    MarketItem item = marketItems.get(i);
                    frameButtons.add(new UiButton(
                            mx + MODAL_W - 134f,
                            rowY + (i * rowH) + 8f,
                            112f,
                            36f,
                            "COMPRAR",
                            "CMD:/comprar " + item.id()
                    ));
                }
            }
            case NONE -> {
            }
        }
        return frameButtons;
    }

    /**
     * Indica se o cursor esta sobre algum botao da HUD ou dentro da janela modal ativa,
     * evitando disparar Click-to-Move no mundo 3D por tras da interface.
     */
    public boolean isPointOverUi(float mouseX, float mouseY, int screenWidth, int screenHeight) {
        if (activeModal != ModalType.NONE) {
            return true;
        }
        List<UiButton> buttons = buildButtons(screenWidth, screenHeight);
        for (int i = 0; i < buttons.size(); i++) {
            if (buttons.get(i).contains(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Processa um clique esquerdo nas coordenadas (mouseX, mouseY).
     * Retorna o comando slash (ex: "/forjar") ou acao local ("LOCAL:AUTO", "LOCAL:CAM"), ou null.
     */
    public String handleClick(float mouseX, float mouseY, int screenWidth, int screenHeight) {
        List<UiButton> buttons = buildButtons(screenWidth, screenHeight);
        for (int i = buttons.size() - 1; i >= 0; i--) {
            UiButton b = buttons.get(i);
            if (!b.contains(mouseX, mouseY)) {
                continue;
            }
            String action = b.actionId();
            if ("CLOSE".equals(action)) {
                close();
                return null;
            }
            if ("OPEN:CLASSES".equals(action)) {
                return toggleModal(ModalType.CLASSES);
            }
            if ("OPEN:FORGE".equals(action)) {
                return toggleModal(ModalType.FORGE);
            }
            if ("OPEN:MARKET".equals(action)) {
                return toggleModal(ModalType.MARKET);
            }
            if ("PRICE:-5".equals(action)) {
                adjustSellPrice(-5);
                return null;
            }
            if ("PRICE:+5".equals(action)) {
                adjustSellPrice(5);
                return null;
            }
            if ("SELL".equals(action)) {
                return "/vender " + sellPriceOre;
            }
            if (action.startsWith("LOCAL:")) {
                return action;
            }
            if (action.startsWith("CMD:")) {
                return action.substring(4);
            }
        }
        return null;
    }
}
