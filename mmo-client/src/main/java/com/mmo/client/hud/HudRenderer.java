package com.mmo.client.hud;

import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.ShaderProgram;
import com.mmo.client.world.AutoCombatController;
import com.mmo.client.world.ClientWorldState;
import com.mmo.client.world.VisualEntity;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.stb.STBEasyFont;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL33.*;

/**
 * Renderizador 2D OpenGL 3.3 Core para a HUD de MMORPG em um unico draw call.
 *
 * Usa {@link STBEasyFont} (lwjgl-stb) e buffers nativos pre-alocados reutilizados
 * entre frames (zero alocacao nativa no loop de renderizacao) e liberados em {@link #close()}.
 */
public final class HudRenderer implements AutoCloseable {

    private static final int FLOATS_PER_VERTEX = 6; // x, y, r, g, b, a
    private static final int MAX_VERTICES = 60_000;
    private static final int STB_BUFFER_BYTES = 64 * 1024;

    private final ShaderProgram shader;
    private final int vaoId;
    private final int vboId;
    private final FloatBuffer vertexBuffer;
    private final ByteBuffer stbTextBuffer;
    private final Matrix4f orthoProjection = new Matrix4f();
    private final Vector4f clipTmp = new Vector4f();

    private int vertexCount = 0;

    public HudRenderer() {
        this.shader = ShaderProgram.createHud2DShader();
        this.vertexBuffer = MemoryUtil.memAllocFloat(MAX_VERTICES * FLOATS_PER_VERTEX);
        this.stbTextBuffer = MemoryUtil.memAlloc(STB_BUFFER_BYTES);

        this.vaoId = glGenVertexArrays();
        this.vboId = glGenBuffers();

        glBindVertexArray(vaoId);
        glBindBuffer(GL_ARRAY_BUFFER, vboId);
        glBufferData(GL_ARRAY_BUFFER, (long) MAX_VERTICES * FLOATS_PER_VERTEX * Float.BYTES, GL_DYNAMIC_DRAW);

        int stride = FLOATS_PER_VERTEX * Float.BYTES;
        glVertexAttribPointer(0, 2, GL_FLOAT, false, stride, 0L);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(1, 4, GL_FLOAT, false, stride, 2L * Float.BYTES);
        glEnableVertexAttribArray(1);

        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glBindVertexArray(0);
    }

    public void render(
            int screenWidth,
            int screenHeight,
            String playerName,
            boolean connected,
            ClientWorldState worldState,
            HudState hudState,
            AutoCombatController autoCombat,
            OrbitalCamera.Mode cameraMode,
            Matrix4f viewProjection,
            HudModalManager modalManager,
            float mouseX,
            float mouseY
    ) {
        if (screenWidth <= 0 || screenHeight <= 0) {
            return;
        }

        vertexCount = 0;
        vertexBuffer.clear();

        if (viewProjection != null) {
            drawFloatingDamageTexts(screenWidth, screenHeight, hudState, viewProjection);
        }
        drawCharacterStatusCard(playerName, connected, worldState, hudState);
        drawMinimapAndControls(screenWidth, worldState);
        drawTopCenterContext(screenWidth, worldState, hudState);
        drawEventLogPanel(screenHeight, hudState);
        drawBottomActionBar(screenWidth, screenHeight, worldState, hudState, autoCombat, cameraMode);
        if (modalManager != null) {
            drawModalsAndQuickMenu(screenWidth, screenHeight, worldState, hudState, modalManager, mouseX, mouseY);
        }

        if (vertexCount == 0) {
            return;
        }

        vertexBuffer.flip();

        boolean depthWasEnabled = glIsEnabled(GL_DEPTH_TEST);
        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

        orthoProjection.identity().setOrtho(0f, screenWidth, screenHeight, 0f, -1f, 1f);
        shader.bind();
        shader.setUniformMatrix4f("uProjection", orthoProjection);

        glBindVertexArray(vaoId);
        glBindBuffer(GL_ARRAY_BUFFER, vboId);
        glBufferSubData(GL_ARRAY_BUFFER, 0L, vertexBuffer);
        glDrawArrays(GL_TRIANGLES, 0, vertexCount);

        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glBindVertexArray(0);
        shader.unbind();

        glDisable(GL_BLEND);
        if (depthWasEnabled) {
            glEnable(GL_DEPTH_TEST);
        }
    }

    private void drawCharacterStatusCard(String playerName, boolean connected, ClientWorldState worldState, HudState hudState) {
        float x = 18f;
        float y = 18f;
        float w = 348f;
        float h = 148f;

        drawPanel(x, y, w, h, 0.07f, 0.09f, 0.14f, 0.84f, 0.86f, 0.72f, 0.32f, 0.90f);

        Packet.PlayerProgression prog = worldState.progression();
        VisualEntity local = worldState.localPlayer();

        String safeName = HudState.sanitizeAscii(playerName != null ? playerName : "Hero");
        int combatLv = prog != null ? prog.combatLevel() : 1;
        String header = connected
                ? safeName + "   NV." + combatLv
                : safeName + " (OFFLINE)";
        drawText(x + 14f, y + 10f, 1.95f, header, 0.98f, 0.94f, 0.80f, 1.0f);

        // Badge da Classe evoluivel (estilo Overgeared)
        String cls = hudState.playerClassLabel();
        boolean isLegendary = cls.contains("LENDARIO");
        drawText(x + 14f, y + 32f, 1.45f, "CLASSE: " + cls,
                isLegendary ? 1.0f : 0.56f,
                isLegendary ? 0.82f : 0.90f,
                isLegendary ? 0.22f : 1.0f,
                1.0f);

        // Barra de HP
        float barX = x + 14f;
        float barY = y + 52f;
        float barW = w - 28f;
        float barH = 22f;
        float hpRatio = (local != null && local.hasVitals()) ? local.hpRatio() : 1.0f;
        int curHp = (local != null && local.hasVitals()) ? local.currentHp() : 200;
        int maxHp = (local != null && local.hasVitals()) ? local.maxHp() : 200;

        drawRect(barX, barY, barW, barH, 0.14f, 0.15f, 0.18f, 0.95f);
        drawRect(barX + 2f, barY + 2f, (barW - 4f) * hpRatio, barH - 4f, 0.20f, 0.78f, 0.34f, 0.98f);
        drawBorder(barX, barY, barW, barH, 1.5f, 0.04f, 0.05f, 0.07f, 1.0f);
        drawText(barX + 8f, barY + 5f, 1.6f, "HP  " + curHp + " / " + maxHp, 1.0f, 1.0f, 1.0f, 1.0f);

        // Arma & Dano
        int refineLv = prog != null ? prog.weaponRefineLevel() : 0;
        int dmg = prog != null ? prog.totalAttackDamage() : 25;
        drawText(x + 14f, y + 86f, 1.65f, "ARMA +" + refineLv + "   DANO TOTAL: " + dmg, 0.96f, 0.80f, 0.34f, 1.0f);

        // Aco Sombrio & Mineracao
        int ore = prog != null ? prog.oreBalance() : 0;
        int minLv = prog != null ? prog.miningLevel() : 1;
        drawRect(x + 14f, y + 114f, 12f, 12f, 0.44f, 0.48f, 0.98f, 1.0f);
        drawBorder(x + 14f, y + 114f, 12f, 12f, 1f, 0.85f, 0.88f, 1.0f, 0.9f);
        drawText(x + 32f, y + 114f, 1.65f, "ACO: " + ore + "   MINER. NV." + minLv, 0.78f, 0.84f, 1.0f, 1.0f);
    }

    private void drawMinimapAndControls(int screenWidth, ClientWorldState worldState) {
        float mapW = 196f;
        float mapInner = 168f;
        float mapH = 196f;
        float x = screenWidth - mapW - 18f;
        float y = 18f;

        drawPanel(x, y, mapW, mapH, 0.06f, 0.08f, 0.12f, 0.86f, 0.86f, 0.72f, 0.32f, 0.90f);

        VisualEntity local = worldState.localPlayer();
        String coords = (local != null)
                ? String.format(java.util.Locale.US, "MAPA  %d, %d", Math.round(local.renderX()), Math.round(local.renderZ()))
                : "MAPA  OFFLINE";
        drawText(x + 12f, y + 7f, 1.35f, coords, 0.98f, 0.90f, 0.62f, 1.0f);

        float mx = x + 14f;
        float my = y + 22f;
        // Fundo verde-floresta do mapa (-40..+40)
        drawRect(mx, my, mapInner, mapInner, 0.12f, 0.24f, 0.14f, 0.95f);

        // Vila Segura (-1, -1, raio 7.5)
        float vx = mapCoord(mx, mapInner, -1.0f);
        float vz = mapCoord(my, mapInner, -1.0f);
        float vSize = (15.0f / 80.0f) * mapInner;
        drawRect(vx - vSize * 0.5f, vz - vSize * 0.5f, vSize, vSize, 0.58f, 0.54f, 0.44f, 0.78f);

        // Arena do World Boss (24, -22, raio 8.5)
        float bx = mapCoord(mx, mapInner, 24.0f);
        float bz = mapCoord(my, mapInner, -22.0f);
        float bSize = (17.0f / 80.0f) * mapInner;
        drawRect(bx - bSize * 0.5f, bz - bSize * 0.5f, bSize, bSize, 0.46f, 0.14f, 0.18f, 0.85f);

        // Entidades em tempo real
        int count = worldState.entityCount();
        for (int i = 0; i < count; i++) {
            VisualEntity e = worldState.entityAt(i);
            if (e.isLocalPlayer()) {
                continue;
            }
            float ex = mapCoord(mx, mapInner, e.renderX());
            float ez = mapCoord(my, mapInner, e.renderZ());
            if (e.isBoss()) {
                drawRect(ex - 4.5f, ez - 4.5f, 9f, 9f, 1.0f, 0.78f, 0.18f, 1.0f);
                drawRect(ex - 3.0f, ez - 3.0f, 6f, 6f, 0.96f, 0.16f, 0.20f, 1.0f);
            } else if (e.isBossChest()) {
                drawRect(ex - 4.5f, ez - 4.5f, 9f, 9f, 1.0f, 0.92f, 0.24f, 1.0f);
                drawRect(ex - 2.0f, ez - 2.0f, 4f, 4f, 0.98f, 0.34f, 0.92f, 1.0f);
            } else if (e.entityType() == EntityType.MONSTER) {
                drawRect(ex - 2.5f, ez - 2.5f, 5f, 5f, 0.96f, 0.34f, 0.24f, 0.96f);
            } else if (e.entityType() == EntityType.NPC) {
                drawRect(ex - 3.0f, ez - 3.0f, 6f, 6f, 0.98f, 0.86f, 0.28f, 1.0f);
            } else if (e.entityType() == EntityType.RESOURCE_NODE) {
                drawRect(ex - 2.5f, ez - 2.5f, 5f, 5f, 0.46f, 0.56f, 1.0f, 0.96f);
            } else {
                drawRect(ex - 2.5f, ez - 2.5f, 5f, 5f, 0.45f, 0.92f, 0.96f, 0.95f);
            }
        }

        // Jogador local sempre por cima no radar (branco com borda azul)
        if (local != null) {
            float px = mapCoord(mx, mapInner, local.renderX());
            float pz = mapCoord(my, mapInner, local.renderZ());
            drawRect(px - 4.0f, pz - 4.0f, 8f, 8f, 0.12f, 0.62f, 1.0f, 1.0f);
            drawRect(px - 2.2f, pz - 2.2f, 4.4f, 4.4f, 1.0f, 1.0f, 1.0f, 1.0f);
        }
        drawBorder(mx, my, mapInner, mapInner, 1.5f, 0.35f, 0.40f, 0.48f, 0.90f);

        // Painel compacto de controles logo abaixo do minimapa
        float cy = y + mapH + 8f;
        float ch = 138f;
        drawPanel(x, cy, mapW, ch, 0.06f, 0.08f, 0.12f, 0.74f, 0.42f, 0.48f, 0.58f, 0.72f);
        drawText(x + 10f, cy + 8f, 1.30f, "WASD     : MOVER", 0.88f, 0.92f, 0.96f, 0.95f);
        drawText(x + 10f, cy + 25f, 1.30f, "1-6/ESP  : SKILLS", 0.88f, 0.92f, 0.96f, 0.95f);
        drawText(x + 10f, cy + 42f, 1.30f, "Q        : POCAO CURA", 0.38f, 0.96f, 0.58f, 0.98f);
        drawText(x + 10f, cy + 59f, 1.30f, "E        : BAU/MIN/FER", 0.98f, 0.88f, 0.44f, 0.98f);
        drawText(x + 10f, cy + 76f, 1.30f, "B        : AUTO-COMBATE", 0.46f, 0.95f, 0.58f, 0.98f);
        drawText(x + 10f, cy + 93f, 1.30f, "ENTER    : CHAT / CMD", 0.98f, 0.84f, 0.36f, 0.98f);
        drawText(x + 10f, cy + 110f, 1.30f, "V / B.DIR: CAMERA", 0.88f, 0.92f, 0.96f, 0.95f);
    }

    private static float mapCoord(float origin, float mapSize, float worldCoord) {
        float norm = (worldCoord + 40.0f) / 80.0f;
        float clamped = Math.max(0.03f, Math.min(0.97f, norm));
        return origin + (clamped * mapSize);
    }

    private void drawTopCenterContext(int screenWidth, ClientWorldState worldState, HudState hudState) {
        float topY = 18f;

        // 1. Toast celebratorio de Despertar de Skill
        if (hudState.hasActiveBanner()) {
            String banner = hudState.bannerText();
            float bw = Math.min(screenWidth - 40f, Math.max(420f, textWidth(banner, 1.75f) + 36f));
            float bx = (screenWidth - bw) * 0.5f;
            drawPanel(bx, topY, bw, 40f, 0.22f, 0.10f, 0.30f, 0.92f, 0.98f, 0.78f, 0.20f, 1.0f);
            float tx = bx + (bw - textWidth(banner, 1.75f)) * 0.5f;
            drawText(tx, topY + 13f, 1.75f, banner, 1.0f, 0.92f, 0.42f, 1.0f);
            topY += 48f;
        }

        // 2. Alvo mais proximo (Goblin / World Boss) ou prompt contextual [E] (Bau / Ferreiro / Aco)
        VisualEntity monster = worldState.findNearestMonster(16.0f);
        if (monster != null && monster.hasVitals()) {
            boolean isBoss = monster.isBoss();
            float w = isBoss ? 380f : 280f;
            float h = isBoss ? 60f : 54f;
            float x = (screenWidth - w) * 0.5f;
            if (isBoss) {
                drawPanel(x, topY, w, h, 0.16f, 0.05f, 0.09f, 0.90f, 0.98f, 0.78f, 0.22f, 1.0f);
            } else {
                drawPanel(x, topY, w, h, 0.12f, 0.06f, 0.08f, 0.86f, 0.88f, 0.28f, 0.24f, 0.92f);
            }

            String prefix = isBoss ? "[WORLD BOSS] " : "";
            String label = prefix + HudState.sanitizeAscii(monster.name()).toUpperCase()
                    + "   " + monster.currentHp() + " / " + monster.maxHp();
            drawText(x + 12f, topY + 9f, isBoss ? 1.75f : 1.65f, label,
                    1.0f, isBoss ? 0.90f : 0.88f, isBoss ? 0.46f : 0.86f, 1.0f);

            float barX = x + 12f;
            float barY = topY + (isBoss ? 34f : 30f);
            float barW = w - 24f;
            float barH = isBoss ? 16f : 14f;
            drawRect(barX, barY, barW, barH, 0.18f, 0.10f, 0.12f, 0.95f);
            drawRect(barX + 1.5f, barY + 1.5f, (barW - 3f) * monster.hpRatio(), barH - 3f,
                    isBoss ? 0.95f : 0.90f, isBoss ? 0.18f : 0.22f, isBoss ? 0.26f : 0.18f, 1.0f);
            topY += h + 8f;
        }

        VisualEntity interactable = worldState.findNearestInteractable(3.5f);
        if (interactable != null) {
            boolean isBossChest = interactable.isBossChest();
            boolean isSmith = interactable.entityType() == EntityType.NPC;
            String prompt = isBossChest
                    ? "[E] ABRIR BAU DO WORLD BOSS!"
                    : (isSmith ? "[E] REFINAR ARMA NO FERREIRO" : "[E] MINERAR ACO SOMBRIO");
            float scale = isBossChest ? 1.80f : 1.65f;
            float pw = textWidth(prompt, scale) + 30f;
            float px = (screenWidth - pw) * 0.5f;
            if (isBossChest) {
                drawPanel(px, topY, pw, 36f, 0.24f, 0.14f, 0.04f, 0.94f, 1.00f, 0.84f, 0.20f, 1.0f);
                drawText(px + 15f, topY + 11f, scale, prompt, 1.0f, 0.95f, 0.48f, 1.0f);
            } else if (isSmith) {
                drawPanel(px, topY, pw, 32f, 0.16f, 0.11f, 0.06f, 0.88f, 0.95f, 0.76f, 0.26f, 0.95f);
                drawText(px + 14f, topY + 10f, scale, prompt, 1.0f, 0.92f, 0.56f, 1.0f);
            } else {
                drawPanel(px, topY, pw, 32f, 0.09f, 0.09f, 0.20f, 0.88f, 0.48f, 0.58f, 1.0f, 0.95f);
                drawText(px + 14f, topY + 10f, scale, prompt, 0.80f, 0.88f, 1.0f, 1.0f);
            }
        }
    }

    private void drawFloatingDamageTexts(int screenWidth, int screenHeight, HudState hudState, Matrix4f viewProjection) {
        List<HudState.FloatingText> popups = hudState.floatingTexts();
        for (int i = 0; i < popups.size(); i++) {
            HudState.FloatingText ft = popups.get(i);
            clipTmp.set(ft.worldX(), ft.currentWorldY(), ft.worldZ(), 1.0f).mul(viewProjection);
            if (clipTmp.w <= 0.05f) {
                continue;
            }
            float ndcX = clipTmp.x / clipTmp.w;
            float ndcY = clipTmp.y / clipTmp.w;
            if (ndcX < -1.1f || ndcX > 1.1f || ndcY < -1.1f || ndcY > 1.1f) {
                continue;
            }
            float sx = (ndcX * 0.5f + 0.5f) * screenWidth;
            float sy = (0.5f - ndcY * 0.5f) * screenHeight;
            float scale = 2.15f;
            float tw = textWidth(ft.text(), scale);
            float alpha = ft.alpha();
            // Sombra preta para leitura nitida sobre qualquer terreno
            drawText(sx - (tw * 0.5f) + 2f, sy + 2f, scale, ft.text(), 0.04f, 0.04f, 0.06f, alpha * 0.90f);
            drawText(sx - (tw * 0.5f), sy, scale, ft.text(), ft.r(), ft.g(), ft.b(), alpha);
        }
    }

    private void drawEventLogPanel(int screenHeight, HudState hudState) {
        float w = 440f;
        float h = 148f;
        float x = 18f;
        float y = screenHeight - h - 18f;

        // Barra interativa de Chat / Comandos ([Enter]) logo acima do log
        float chatH = 28f;
        float chatY = y - chatH - 6f;
        if (hudState.isChatActive()) {
            drawPanel(x, chatY, w, chatH, 0.10f, 0.12f, 0.18f, 0.94f, 0.98f, 0.80f, 0.24f, 1.0f);
            String typed = hudState.chatInputText();
            if (typed.length() > 48) {
                typed = typed.substring(typed.length() - 48);
            }
            drawText(x + 10f, chatY + 8f, 1.45f, "> " + typed + "_", 1.0f, 0.98f, 0.86f, 1.0f);
        } else {
            drawPanel(x, chatY, w, chatH, 0.05f, 0.07f, 0.10f, 0.62f, 0.32f, 0.38f, 0.48f, 0.65f);
            drawText(x + 10f, chatY + 8f, 1.30f, "[ENTER] Chat / Comandos (/classe /forjar /mercado)", 0.72f, 0.78f, 0.88f, 0.85f);
        }

        drawPanel(x, y, w, h, 0.05f, 0.07f, 0.10f, 0.74f, 0.36f, 0.42f, 0.54f, 0.75f);
        drawText(x + 10f, y + 8f, 1.45f, "EVENTOS & COMBATE", 0.78f, 0.84f, 0.92f, 0.90f);

        List<HudState.LogEntry> entries = hudState.logEntries();
        float lineY = y + 28f;
        for (int i = 0; i < entries.size(); i++) {
            HudState.LogEntry entry = entries.get(i);
            float r;
            float g;
            float b;
            switch (entry.kind()) {
                case AWAKEN -> {
                    r = 1.0f;
                    g = 0.82f;
                    b = 0.22f;
                }
                case COMBAT -> {
                    r = 0.98f;
                    g = 0.56f;
                    b = 0.48f;
                }
                case MINING -> {
                    r = 0.68f;
                    g = 0.76f;
                    b = 1.0f;
                }
                case BLACKSMITH -> {
                    r = 0.42f;
                    g = 0.94f;
                    b = 0.86f;
                }
                case SYSTEM -> {
                    r = 0.88f;
                    g = 0.94f;
                    b = 0.76f;
                }
                case CHAT -> {
                    r = 0.95f;
                    g = 0.96f;
                    b = 0.98f;
                }
                default -> {
                    r = 0.9f;
                    g = 0.9f;
                    b = 0.9f;
                }
            }
            String text = entry.text();
            if (text.length() > 54) {
                text = text.substring(0, 51) + "...";
            }
            drawText(x + 10f, lineY, 1.35f, text, r, g, b, 0.98f);
            lineY += 19f;
        }
    }

    private void drawBottomActionBar(
            int screenWidth,
            int screenHeight,
            ClientWorldState worldState,
            HudState hudState,
            AutoCombatController autoCombat,
            OrbitalCamera.Mode cameraMode
    ) {
        int slots = 6;
        float slotSize = 66f;
        float gap = 7f;
        float badgeW = 98f;
        float healBlockW = slotSize + 12f;
        float totalW = healBlockW + (slots * slotSize) + ((slots - 1) * gap) + 12f + badgeW + gap + badgeW;
        float startX = (screenWidth - totalW) * 0.5f;
        // Evita sobreposicao com o log no canto inferior esquerdo em telas estreitas
        float minStartX = 468f;
        if (startX < minStartX && (minStartX + totalW + 14f) <= screenWidth) {
            startX = minStartX;
        }
        float y = screenHeight - slotSize - 18f;

        // Slot [Q] Pocao de Vida / Cura (+80 HP, 8s cooldown)
        drawPanel(startX, y, slotSize, slotSize,
                0.08f, 0.16f, 0.11f, 0.92f,
                0.28f, 0.88f, 0.44f, 0.96f);
        drawRect(startX + 5f, y + 22f, slotSize - 10f, 22f, 0.14f, 0.44f, 0.22f, 0.95f);
        drawText(startX + 6f, y + 6f, 1.45f, "[Q]", 0.90f, 1.0f, 0.86f, 1.0f);
        drawText(startX + 10f, y + 27f, 1.40f, "CURA", 1.0f, 1.0f, 1.0f, 1.0f);
        drawText(startX + 9f, y + 50f, 1.20f, "+80 HP", 0.44f, 0.98f, 0.58f, 0.98f);
        float healCdRatio = hudState.healCooldownRatio();
        if (healCdRatio > 0.01f) {
            float cdH = (slotSize - 4f) * healCdRatio;
            drawRect(startX + 2f, y + (slotSize - 2f - cdH), slotSize - 4f, cdH,
                    0.02f, 0.03f, 0.06f, 0.74f);
            String cdText = String.format(java.util.Locale.US, "%.1fs", hudState.healCooldownRemaining());
            drawText(startX + 15f, y + 26f, 1.6f, cdText, 1.0f, 0.92f, 0.40f, 1.0f);
        }

        float skillsStartX = startX + healBlockW;
        for (int i = 0; i < slots; i++) {
            float sx = skillsStartX + (i * (slotSize + gap));
            Short skillId = (i == 0) ? Short.valueOf((short) 0) : worldState.unlockedSkillAtSlot(i);

            if (skillId != null) {
                ClientSkillMeta.SkillVisual meta = ClientSkillMeta.of(skillId);
                drawPanel(sx, y, slotSize, slotSize,
                        0.10f, 0.12f, 0.17f, 0.90f,
                        meta.r(), meta.g(), meta.b(), 0.95f);

                // Tarja interna colorida pela raridade
                drawRect(sx + 5f, y + 22f, slotSize - 10f, 22f,
                        meta.r() * 0.35f, meta.g() * 0.35f, meta.b() * 0.35f, 0.95f);

                drawText(sx + 6f, y + 6f, 1.45f, "[" + (i + 1) + "]", 0.98f, 0.96f, 0.84f, 1.0f);
                drawText(sx + 7f, y + 27f, 1.40f, meta.shortLabel(), 1.0f, 1.0f, 1.0f, 1.0f);
                drawText(sx + 6f, y + 51f, 1.20f, meta.rarityLabel(), meta.r(), meta.g(), meta.b(), 0.95f);

                // Cortina de cooldown
                float cdRatio = hudState.skillCooldownRatio(skillId);
                if (cdRatio > 0.01f) {
                    float cdH = (slotSize - 4f) * cdRatio;
                    drawRect(sx + 2f, y + (slotSize - 2f - cdH), slotSize - 4f, cdH,
                            0.02f, 0.03f, 0.06f, 0.72f);
                    float rem = hudState.skillCooldownRemaining(skillId);
                    String cdText = String.format(java.util.Locale.US, "%.1fs", rem);
                    drawText(sx + 16f, y + 26f, 1.6f, cdText, 1.0f, 0.92f, 0.40f, 1.0f);
                }
            } else {
                drawPanel(sx, y, slotSize, slotSize,
                        0.06f, 0.07f, 0.10f, 0.70f,
                        0.28f, 0.32f, 0.38f, 0.65f);
                drawText(sx + 6f, y + 6f, 1.40f, "[" + (i + 1) + "]", 0.50f, 0.54f, 0.60f, 0.85f);
                drawText(sx + 14f, y + 30f, 1.35f, "LOCK", 0.40f, 0.44f, 0.50f, 0.75f);
            }
        }

        // Badge AUTO-COMBATE [B]
        float autoX = skillsStartX + (slots * slotSize) + ((slots - 1) * gap) + 12f;
        boolean autoOn = autoCombat.isEnabled();
        if (autoOn) {
            drawPanel(autoX, y, badgeW, slotSize,
                    0.10f, 0.28f, 0.16f, 0.94f,
                    0.34f, 0.96f, 0.52f, 1.0f);
            drawText(autoX + 10f, y + 12f, 1.55f, "AUTO [B]", 0.95f, 1.0f, 0.86f, 1.0f);
            drawText(autoX + 18f, y + 38f, 1.85f, "ATIVO", 0.42f, 1.0f, 0.58f, 1.0f);
        } else {
            drawPanel(autoX, y, badgeW, slotSize,
                    0.09f, 0.10f, 0.14f, 0.84f,
                    0.46f, 0.50f, 0.58f, 0.85f);
            drawText(autoX + 10f, y + 12f, 1.55f, "AUTO [B]", 0.80f, 0.84f, 0.90f, 0.95f);
            drawText(autoX + 24f, y + 38f, 1.75f, "OFF", 0.60f, 0.64f, 0.70f, 0.90f);
        }

        // Badge CAMERA [V]
        float camX = autoX + badgeW + gap;
        boolean topDown = (cameraMode == OrbitalCamera.Mode.TOP_DOWN_ARCADE);
        drawPanel(camX, y, badgeW, slotSize,
                0.09f, 0.12f, 0.18f, 0.86f,
                0.48f, 0.72f, 0.96f, 0.90f);
        drawText(camX + 14f, y + 12f, 1.50f, "CAM [V]", 0.86f, 0.92f, 1.0f, 1.0f);
        drawText(camX + 10f, y + 39f, 1.45f, topDown ? "TOP-DOWN" : "LIVRE 3D", 0.58f, 0.86f, 1.0f, 1.0f);
    }

    private void drawModalsAndQuickMenu(
            int screenWidth,
            int screenHeight,
            ClientWorldState worldState,
            HudState hudState,
            HudModalManager modalManager,
            float mouseX,
            float mouseY
    ) {
        List<HudModalManager.UiButton> buttons = modalManager.buildButtons(screenWidth, screenHeight);

        // 1. Sempre desenha os 3 botoes rapidos [C] CLASSES | [I] FORJA | [M] MERCADO
        HudModalManager.ModalType active = modalManager.activeModal();
        for (int i = 0; i < Math.min(3, buttons.size()); i++) {
            HudModalManager.UiButton b = buttons.get(i);
            boolean selected = (i == 0 && active == HudModalManager.ModalType.CLASSES)
                    || (i == 1 && active == HudModalManager.ModalType.FORGE)
                    || (i == 2 && active == HudModalManager.ModalType.MARKET);
            boolean hover = b.contains(mouseX, mouseY);
            drawUiButton(b, hover, selected);
        }

        if (active == HudModalManager.ModalType.NONE) {
            return;
        }

        // Fundo escurecido leve atras do modal
        drawRect(0f, 0f, screenWidth, screenHeight, 0.02f, 0.03f, 0.06f, 0.42f);

        float mx = (screenWidth - HudModalManager.MODAL_W) * 0.5f;
        float my = (screenHeight - HudModalManager.MODAL_H) * 0.5f;
        drawPanel(mx, my, HudModalManager.MODAL_W, HudModalManager.MODAL_H,
                0.07f, 0.09f, 0.14f, 0.96f,
                0.92f, 0.76f, 0.30f, 0.98f);
        drawRect(mx + 2f, my + 2f, HudModalManager.MODAL_W - 4f, 44f, 0.12f, 0.14f, 0.22f, 0.95f);

        switch (active) {
            case CLASSES -> {
                drawText(mx + 18f, my + 15f, 1.85f, "CLASSES EVOLUIVEIS   (ATUAL: " + hudState.playerClassLabel() + ")",
                        0.98f, 0.90f, 0.54f, 1.0f);
                drawClassRow(mx, my + 62f, "GUERREIRO", "+20% Dano de Combate  |  +30 HP Max", "Requisito: Livre", 0.95f, 0.48f, 0.42f);
                drawClassRow(mx, my + 128f, "MINERADOR", "+2 Aco Sombrio extra por coleta  |  +10 HP Max", "Requisito: Livre", 0.56f, 0.78f, 1.0f);
                drawClassRow(mx, my + 194f, "FERREIRO", "+15% Sucesso Refino  |  Libera Forja de Armas", "Requisito: Miner. Nv.2 ou 6 Aco", 0.42f, 0.96f, 0.78f);
                drawClassRow(mx, my + 260f, "FERREIRO LENDARIO (SECRETA)", "+25% Dano | +50 HP | +20% Refino | 2.5x Lendaria", "Requisito: Arma +5 ou Skill Mitica", 1.0f, 0.80f, 0.22f);
            }
            case FORGE -> {
                Packet.PlayerProgression prog = worldState.progression();
                int ore = prog != null ? prog.oreBalance() : 0;
                int effLv = prog != null ? Math.max(prog.combatLevel(), prog.miningLevel()) : 1;
                drawText(mx + 18f, my + 15f, 1.85f, "FORJA & MOCHILA   (ACO SOMBRIO: " + ore + ")",
                        0.98f, 0.90f, 0.54f, 1.0f);

                drawPanel(mx + 22f, my + 60f, HudModalManager.MODAL_W - 44f, 102f,
                        0.09f, 0.11f, 0.17f, 0.94f, 0.42f, 0.48f, 0.62f, 0.85f);
                drawText(mx + 34f, my + 74f, 1.55f, "EQUIPADA: " + modalManager.equippedWeaponText(), 0.98f, 0.88f, 0.46f, 1.0f);
                drawText(mx + 34f, my + 104f, 1.55f, "MOCHILA : " + modalManager.stashedWeaponText(), 0.68f, 0.94f, 1.0f, 1.0f);
                drawText(mx + 34f, my + 134f, 1.35f, "CLASSE: " + hudState.playerClassLabel() + "  (Ferreiros podem forjar armas com UUID unico)",
                        0.76f, 0.82f, 0.90f, 0.95f);

                // Secao de Venda no Mercado com indicador de nivel minimo
                boolean canSell = effLv >= modalManager.minMarketSellLevel();
                String sellHeader = canSell
                        ? "ANUNCIAR ARMA DA MOCHILA NO MERCADO GLOBAL (LIBERADO NV." + effLv + ")"
                        : "VENDA NO MERCADO BLOQUEADA: EXIGE NV." + modalManager.minMarketSellLevel() + " (COMBATE OU MINERACAO)";
                drawText(mx + 22f, my + 246f, 1.35f, sellHeader,
                        canSell ? 0.46f : 0.98f, canSell ? 0.96f : 0.46f, canSell ? 0.58f : 0.42f, 1.0f);

                drawPanel(mx + 74f, my + 278f, 108f, 38f, 0.08f, 0.10f, 0.15f, 0.95f, 0.52f, 0.58f, 0.72f, 0.90f);
                drawText(mx + 92f, my + 290f, 1.65f, modalManager.sellPriceOre() + " ACO", 1.0f, 0.92f, 0.42f, 1.0f);

                drawText(mx + 22f, my + 336f, 1.30f, "Dica: World Boss tambem dropa armas negociaveis para qualquer classe vender!",
                        0.72f, 0.78f, 0.88f, 0.90f);
            }
            case MARKET -> {
                Packet.PlayerProgression prog = worldState.progression();
                int ore = prog != null ? prog.oreBalance() : 0;
                drawText(mx + 18f, my + 15f, 1.85f, "MERCADO GLOBAL   (SEU ACO: " + ore + ")",
                        0.98f, 0.90f, 0.54f, 1.0f);
                drawText(mx + 22f, my + 52f, 1.30f, "Jogadores Nv." + modalManager.minMarketSellLevel()
                                + "+ podem vender armas da mochila em [I] FORJA.",
                        0.76f, 0.84f, 0.94f, 0.95f);

                List<HudModalManager.MarketItem> items = modalManager.marketItems();
                if (items.isEmpty()) {
                    drawPanel(mx + 22f, my + 90f, HudModalManager.MODAL_W - 44f, 110f,
                            0.09f, 0.11f, 0.16f, 0.90f, 0.36f, 0.42f, 0.54f, 0.80f);
                    drawText(mx + 44f, my + 126f, 1.55f, "Nenhum item listado no momento.", 0.88f, 0.90f, 0.95f, 0.95f);
                    drawText(mx + 44f, my + 154f, 1.35f, "Ferreiros ou cacadores de World Boss Nv." + modalManager.minMarketSellLevel()
                            + "+ podem anunciar em [I]!", 0.68f, 0.78f, 0.90f, 0.90f);
                } else {
                    int maxRows = Math.min(5, items.size());
                    float rowY = my + 74f;
                    float rowH = 54f;
                    for (int i = 0; i < maxRows; i++) {
                        HudModalManager.MarketItem item = items.get(i);
                        float ry = rowY + (i * rowH);
                        drawPanel(mx + 22f, ry, HudModalManager.MODAL_W - 44f, 48f,
                                0.10f, 0.12f, 0.18f, 0.94f, 0.48f, 0.54f, 0.68f, 0.85f);
                        String title = "#" + item.id() + " [" + item.rarity() + "] " + item.name() + " (+" + item.bonusAtk() + " ATK)";
                        drawText(mx + 32f, ry + 8f, 1.45f, HudState.sanitizeAscii(title), 1.0f, 0.92f, 0.54f, 1.0f);
                        String sub = "Preco: " + item.priceOre() + " Aco   |   Vendedor: " + item.sellerName();
                        drawText(mx + 32f, ry + 28f, 1.30f, HudState.sanitizeAscii(sub), 0.74f, 0.86f, 1.0f, 0.95f);
                    }
                }
            }
            case NONE -> {
            }
        }

        // Desenha todos os botoes clicaveis do modal (indice 3 em diante)
        for (int i = 3; i < buttons.size(); i++) {
            HudModalManager.UiButton b = buttons.get(i);
            boolean hover = b.contains(mouseX, mouseY);
            drawUiButton(b, hover, false);
        }
    }

    private void drawClassRow(float mx, float ry, String title, String bonus, String req, float r, float g, float b) {
        drawPanel(mx + 22f, ry, HudModalManager.MODAL_W - 44f, 58f,
                0.10f, 0.12f, 0.18f, 0.94f, r * 0.75f, g * 0.75f, b * 0.75f, 0.90f);
        drawText(mx + 34f, ry + 7f, 1.50f, title, r, g, b, 1.0f);
        drawText(mx + 34f, ry + 26f, 1.25f, bonus, 0.90f, 0.94f, 0.98f, 0.95f);
        drawText(mx + 34f, ry + 42f, 1.20f, req, 0.70f, 0.76f, 0.84f, 0.90f);
    }

    private void drawUiButton(HudModalManager.UiButton b, boolean hover, boolean active) {
        float bgR = active ? 0.20f : (hover ? 0.18f : 0.10f);
        float bgG = active ? 0.28f : (hover ? 0.24f : 0.13f);
        float bgB = active ? 0.18f : (hover ? 0.34f : 0.20f);
        float bdR = active ? 0.98f : (hover ? 0.98f : 0.56f);
        float bdG = active ? 0.82f : (hover ? 0.84f : 0.64f);
        float bdB = active ? 0.26f : (hover ? 0.34f : 0.78f);

        if ("CLOSE".equals(b.actionId())) {
            bgR = hover ? 0.62f : 0.38f;
            bgG = 0.12f;
            bgB = 0.14f;
            bdR = 0.98f;
            bdG = 0.40f;
            bdB = 0.38f;
        }
        drawPanel(b.x(), b.y(), b.w(), b.h(), bgR, bgG, bgB, 0.95f, bdR, bdG, bdB, 0.98f);
        float scale = b.h() >= 36f ? 1.40f : 1.30f;
        float tw = textWidth(b.label(), scale);
        float tx = b.x() + Math.max(4f, (b.w() - tw) * 0.5f);
        float ty = b.y() + Math.max(4f, (b.h() - (8f * scale)) * 0.5f);
        drawText(tx, ty, scale, b.label(), 0.98f, 0.98f, 0.94f, 1.0f);
    }

    private void drawPanel(
            float x, float y, float w, float h,
            float bgR, float bgG, float bgB, float bgA,
            float bdR, float bdG, float bdB, float bdA
    ) {
        drawRect(x, y, w, h, bgR, bgG, bgB, bgA);
        drawBorder(x, y, w, h, 2.0f, bdR, bdG, bdB, bdA);
    }

    private void drawBorder(float x, float y, float w, float h, float t, float r, float g, float b, float a) {
        drawRect(x, y, w, t, r, g, b, a);
        drawRect(x, y + h - t, w, t, r, g, b, a);
        drawRect(x, y + t, t, h - (2f * t), r, g, b, a);
        drawRect(x + w - t, y + t, t, h - (2f * t), r, g, b, a);
    }

    private void drawRect(float x, float y, float w, float h, float r, float g, float b, float a) {
        if (w <= 0f || h <= 0f || vertexCount + 6 > MAX_VERTICES) {
            return;
        }
        putVertex(x, y, r, g, b, a);
        putVertex(x + w, y, r, g, b, a);
        putVertex(x + w, y + h, r, g, b, a);

        putVertex(x, y, r, g, b, a);
        putVertex(x + w, y + h, r, g, b, a);
        putVertex(x, y + h, r, g, b, a);
    }

    private void drawText(float x, float y, float scale, String text, float r, float g, float b, float a) {
        if (text == null || text.isEmpty()) {
            return;
        }
        stbTextBuffer.clear();
        int numQuads = STBEasyFont.stb_easy_font_print(0f, 0f, text, null, stbTextBuffer);
        for (int q = 0; q < numQuads; q++) {
            if (vertexCount + 6 > MAX_VERTICES) {
                return;
            }
            int base = q * 64; // 4 vertices * 16 bytes
            float x0 = x + (stbTextBuffer.getFloat(base) * scale);
            float y0 = y + (stbTextBuffer.getFloat(base + 4) * scale);
            float x1 = x + (stbTextBuffer.getFloat(base + 16) * scale);
            float y1 = y + (stbTextBuffer.getFloat(base + 20) * scale);
            float x2 = x + (stbTextBuffer.getFloat(base + 32) * scale);
            float y2 = y + (stbTextBuffer.getFloat(base + 36) * scale);
            float x3 = x + (stbTextBuffer.getFloat(base + 48) * scale);
            float y3 = y + (stbTextBuffer.getFloat(base + 52) * scale);

            putVertex(x0, y0, r, g, b, a);
            putVertex(x1, y1, r, g, b, a);
            putVertex(x2, y2, r, g, b, a);

            putVertex(x0, y0, r, g, b, a);
            putVertex(x2, y2, r, g, b, a);
            putVertex(x3, y3, r, g, b, a);
        }
    }

    private static float textWidth(String text, float scale) {
        return STBEasyFont.stb_easy_font_width(text) * scale;
    }

    private void putVertex(float x, float y, float r, float g, float b, float a) {
        vertexBuffer.put(x).put(y).put(r).put(g).put(b).put(a);
        vertexCount++;
    }

    @Override
    public void close() {
        shader.close();
        glDeleteBuffers(vboId);
        glDeleteVertexArrays(vaoId);
        MemoryUtil.memFree(vertexBuffer);
        MemoryUtil.memFree(stbTextBuffer);
    }
}
