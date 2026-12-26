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
            VisualEntity selectedTarget,
            float mouseX,
            float mouseY
    ) {
        if (screenWidth <= 0 || screenHeight <= 0) {
            return;
        }

        vertexCount = 0;
        vertexBuffer.clear();

        if (viewProjection != null) {
            drawWorldNametags(screenWidth, screenHeight, worldState, selectedTarget, viewProjection);
            drawFloatingDamageTexts(screenWidth, screenHeight, hudState, viewProjection);
        }
        drawCharacterStatusCard(playerName, connected, worldState, hudState);
        drawMinimapAndQuestGuide(screenWidth, worldState, hudState);
        drawTopCenterContext(screenWidth, worldState, hudState, selectedTarget);
        drawEventLogPanel(screenHeight, hudState);
        drawBottomActionBar(screenWidth, screenHeight, worldState, hudState, autoCombat, cameraMode);
        if (modalManager != null) {
            drawModalsAndQuickMenu(screenWidth, screenHeight, worldState, hudState, autoCombat, modalManager, mouseX, mouseY);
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

    private void drawWorldNametags(
            int screenWidth,
            int screenHeight,
            ClientWorldState worldState,
            VisualEntity selectedTarget,
            Matrix4f viewProjection
    ) {
        VisualEntity local = worldState.localPlayer();
        int count = worldState.entityCount();
        for (int i = 0; i < count; i++) {
            VisualEntity e = worldState.entityAt(i);
            if (e.isLocalPlayer()) {
                continue;
            }
            if (local != null) {
                float dx = e.renderX() - local.renderX();
                float dz = e.renderZ() - local.renderZ();
                if ((dx * dx + dz * dz) > (28.0f * 28.0f)) {
                    continue;
                }
            }

            float tagY = switch (e.entityType()) {
                case MONSTER -> e.isBoss() ? 3.35f : 2.02f;
                case NPC -> 2.38f;
                case RESOURCE_NODE -> e.isBossChest() ? 1.55f : 1.75f;
                case PLAYER -> 2.48f;
            };
            clipTmp.set(e.renderX(), e.renderY() + tagY, e.renderZ(), 1.0f).mul(viewProjection);
            if (clipTmp.w <= 0.1f) {
                continue;
            }
            float ndcX = clipTmp.x / clipTmp.w;
            float ndcY = clipTmp.y / clipTmp.w;
            if (ndcX < -1.05f || ndcX > 1.05f || ndcY < -1.05f || ndcY > 1.05f) {
                continue;
            }
            float sx = (ndcX * 0.5f + 0.5f) * screenWidth;
            float sy = (0.5f - ndcY * 0.5f) * screenHeight;

            boolean isSelected = selectedTarget != null && selectedTarget.entityId().equals(e.entityId());
            String rawName = HudState.sanitizeAscii(e.name());
            String tag;
            float r;
            float g;
            float b;
            float scale = 1.25f;

            if (e.isBoss()) {
                tag = "<WORLD BOSS> " + rawName.toUpperCase();
                r = 1.0f;
                g = 0.82f;
                b = 0.24f;
                scale = 1.45f;
            } else if (e.isBossChest()) {
                tag = "[BAU LENDARIO] " + rawName + " [E]";
                r = 1.0f;
                g = 0.92f;
                b = 0.32f;
                scale = 1.40f;
            } else if (e.entityType() == EntityType.NPC) {
                tag = "[MESTRE] " + rawName;
                r = 0.98f;
                g = 0.86f;
                b = 0.42f;
                scale = 1.35f;
            } else if (e.entityType() == EntityType.RESOURCE_NODE) {
                tag = rawName + " [MINERAR]";
                r = 0.66f;
                g = 0.78f;
                b = 1.0f;
            } else if (e.entityType() == EntityType.MONSTER) {
                tag = isSelected ? (">> " + rawName + " <<") : rawName;
                r = isSelected ? 1.0f : 0.96f;
                g = isSelected ? 0.88f : 0.62f;
                b = isSelected ? 0.30f : 0.56f;
            } else {
                tag = rawName;
                r = 0.56f;
                g = 0.96f;
                b = 1.0f;
            }

            float tw = textWidth(tag, scale);
            float bx = sx - (tw * 0.5f) - 6f;
            float by = sy - 4f;
            drawRect(bx, by, tw + 12f, (8f * scale) + 7f, 0.03f, 0.04f, 0.07f, isSelected ? 0.82f : 0.56f);
            if (isSelected || e.isBoss() || e.isBossChest()) {
                drawBorder(bx, by, tw + 12f, (8f * scale) + 7f, 1.0f, r, g, b, 0.85f);
            }
            drawText(sx - (tw * 0.5f), sy, scale, tag, r, g, b, 0.98f);
        }
    }

    private void drawCharacterStatusCard(String playerName, boolean connected, ClientWorldState worldState, HudState hudState) {
        float x = 18f;
        float y = 18f;
        float w = 296f;
        float h = 158f;

        // Painel Dark-Obsidian & Ouro Polido estilo AVATARA
        drawPanel(x, y, w, h, 0.05f, 0.06f, 0.10f, 0.90f, 0.90f, 0.74f, 0.30f, 0.96f);
        drawRect(x + 2f, y + 2f, w - 4f, 28f, 0.12f, 0.10f, 0.06f, 0.92f);

        Packet.PlayerProgression prog = worldState.progression();
        VisualEntity local = worldState.localPlayer();

        String safeName = HudState.sanitizeAscii(playerName != null ? playerName : "Hero");
        int combatLv = prog != null ? prog.combatLevel() : 1;
        int curHp = (local != null && local.hasVitals()) ? local.currentHp() : 200;
        int maxHp = (local != null && local.hasVitals()) ? local.maxHp() : 200;
        String cls = hudState.playerClassLabel();
        int cp = HudState.computeCombatPower(prog, cls, maxHp);

        String header = connected
                ? safeName + "  NV." + combatLv
                : safeName + " (OFFLINE)";
        drawText(x + 12f, y + 8f, 1.75f, header, 1.0f, 0.95f, 0.82f, 1.0f);

        // Badge Dourado de PODER (CP) no canto direito do card (marca registrada do AVATARA / MIR4)
        String cpText = "CP " + cp;
        float cpW = textWidth(cpText, 1.55f);
        drawText(x + w - cpW - 12f, y + 9f, 1.55f, cpText, 1.0f, 0.82f, 0.22f, 1.0f);

        boolean isLegendary = cls.contains("LENDARIO");
        drawText(x + 12f, y + 36f, 1.40f, "AVATAR: " + cls,
                isLegendary ? 1.0f : 0.62f,
                isLegendary ? 0.84f : 0.90f,
                isLegendary ? 0.24f : 1.0f,
                1.0f);

        // Barra de HP com brilho esmeralda
        float barX = x + 12f;
        float barY = y + 56f;
        float barW = w - 24f;
        float barH = 22f;
        float hpRatio = (local != null && local.hasVitals()) ? local.hpRatio() : 1.0f;

        drawRect(barX, barY, barW, barH, 0.12f, 0.13f, 0.16f, 0.96f);
        drawRect(barX + 2f, barY + 2f, (barW - 4f) * hpRatio, barH - 4f, 0.18f, 0.76f, 0.36f, 0.98f);
        drawRect(barX + 2f, barY + 2f, (barW - 4f) * hpRatio, 5f, 0.42f, 0.95f, 0.56f, 0.45f);
        drawBorder(barX, barY, barW, barH, 1.5f, 0.62f, 0.52f, 0.24f, 0.90f);
        drawText(barX + 8f, barY + 5f, 1.55f, "HP  " + curHp + " / " + maxHp, 1.0f, 1.0f, 1.0f, 1.0f);

        // Arma & Dano
        int refineLv = prog != null ? prog.weaponRefineLevel() : 0;
        int dmg = prog != null ? prog.totalAttackDamage() : 25;
        drawText(x + 12f, y + 88f, 1.55f, "ARMA +" + refineLv + "   ATK: " + dmg, 0.98f, 0.82f, 0.34f, 1.0f);

        // Aco Sombrio & Mineracao
        int ore = prog != null ? prog.oreBalance() : 0;
        int minLv = prog != null ? prog.miningLevel() : 1;
        drawRect(x + 12f, y + 116f, 11f, 11f, 0.48f, 0.42f, 0.98f, 1.0f);
        drawBorder(x + 12f, y + 116f, 11f, 11f, 1f, 0.88f, 0.86f, 1.0f, 0.95f);
        drawText(x + 28f, y + 115f, 1.50f, "ACO: " + ore + "   MINER. NV." + minLv, 0.78f, 0.86f, 1.0f, 1.0f);

        int skillsCount = prog != null ? prog.unlockedSkillIds().size() : 1;
        drawText(x + 12f, y + 138f, 1.25f, "SKILLS DESPERTADAS: " + skillsCount + " / 6", 0.74f, 0.78f, 0.86f, 0.92f);
    }

    private void drawMinimapAndQuestGuide(int screenWidth, ClientWorldState worldState, HudState hudState) {
        float mapW = 216f;
        float mapInner = 188f;
        float mapH = 216f;
        float x = screenWidth - mapW - 18f;
        float y = 18f;

        drawPanel(x, y, mapW, mapH, 0.05f, 0.06f, 0.10f, 0.90f, 0.90f, 0.74f, 0.30f, 0.95f);

        VisualEntity local = worldState.localPlayer();
        String coords = (local != null)
                ? String.format(java.util.Locale.US, "REINO MEDIEVAL  %d,%d", Math.round(local.renderX()), Math.round(local.renderZ()))
                : "REINO MEDIEVAL";
        drawText(x + 12f, y + 7f, 1.25f, coords, 0.98f, 0.88f, 0.54f, 1.0f);

        float mx = x + 14f;
        float my = y + 22f;
        drawRect(mx, my, mapInner, mapInner, 0.11f, 0.23f, 0.13f, 0.96f);

        // Vila Segura (0, 0)
        float vx = mapCoord(mx, mapInner, 0.0f);
        float vz = mapCoord(my, mapInner, 0.0f);
        float vSize = (18.0f / 80.0f) * mapInner;
        drawRect(vx - vSize * 0.5f, vz - vSize * 0.5f, vSize, vSize, 0.62f, 0.56f, 0.44f, 0.82f);

        // Mina de Aco Sombrio (-23, -1.5)
        float qx = mapCoord(mx, mapInner, -23.0f);
        float qz = mapCoord(my, mapInner, -1.5f);
        drawRect(qx - 9f, qz - 9f, 18f, 18f, 0.26f, 0.24f, 0.42f, 0.85f);

        // Arena do World Boss (24, -22)
        float bx = mapCoord(mx, mapInner, 24.0f);
        float bz = mapCoord(my, mapInner, -22.0f);
        float bSize = (18.0f / 80.0f) * mapInner;
        drawRect(bx - bSize * 0.5f, bz - bSize * 0.5f, bSize, bSize, 0.48f, 0.14f, 0.18f, 0.88f);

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

        if (local != null) {
            float px = mapCoord(mx, mapInner, local.renderX());
            float pz = mapCoord(my, mapInner, local.renderZ());
            drawRect(px - 4.0f, pz - 4.0f, 8f, 8f, 0.12f, 0.62f, 1.0f, 1.0f);
            drawRect(px - 2.2f, pz - 2.2f, 4.4f, 4.4f, 1.0f, 1.0f, 1.0f, 1.0f);
        }
        drawBorder(mx, my, mapInner, mapInner, 1.5f, 0.68f, 0.56f, 0.26f, 0.90f);

        // Tracker de Jornada / Missao Ativa estilo AVATARA logo abaixo do minimapa!
        float qy = y + mapH + 8f;
        float qh = 68f;
        drawPanel(x, qy, mapW, qh, 0.06f, 0.07f, 0.12f, 0.88f, 0.92f, 0.76f, 0.30f, 0.92f);
        String[] quest = HudState.computeActiveQuestLines(worldState.progression(), hudState.playerClassLabel());
        drawText(x + 10f, qy + 8f, 1.25f, "[MISSAO] " + quest[0], 1.0f, 0.86f, 0.32f, 1.0f);
        String obj = quest[1];
        if (obj.length() > 28) {
            int split = obj.lastIndexOf(' ', 27);
            if (split <= 0) split = 27;
            drawText(x + 10f, qy + 28f, 1.18f, obj.substring(0, split), 0.90f, 0.94f, 0.98f, 0.96f);
            drawText(x + 10f, qy + 45f, 1.18f, obj.substring(split).trim(), 0.76f, 0.88f, 1.0f, 0.96f);
        } else {
            drawText(x + 10f, qy + 32f, 1.20f, obj, 0.90f, 0.94f, 0.98f, 0.96f);
        }

        // Resumo enxuto de controles (Mouse Click-to-Move + Teclado)
        float cy = qy + qh + 8f;
        float ch = 96f;
        drawPanel(x, cy, mapW, ch, 0.05f, 0.06f, 0.10f, 0.74f, 0.44f, 0.48f, 0.58f, 0.72f);
        drawText(x + 10f, cy + 8f, 1.22f, "CLIQUE ESQ : MOVER / ALVO", 1.0f, 0.90f, 0.48f, 0.98f);
        drawText(x + 10f, cy + 25f, 1.22f, "WASD / 1-6 : MOVER / SKILL", 0.88f, 0.92f, 0.96f, 0.95f);
        drawText(x + 10f, cy + 42f, 1.22f, "Q / E      : CURA / USAR", 0.42f, 0.96f, 0.60f, 0.98f);
        drawText(x + 10f, cy + 59f, 1.22f, "C / I / M  : AVATAR/FORJA", 0.72f, 0.86f, 1.0f, 0.98f);
        drawText(x + 10f, cy + 76f, 1.22f, "B.DIR / V  : GIRAR / CAM", 0.88f, 0.92f, 0.96f, 0.95f);
    }

    private static float mapCoord(float origin, float mapSize, float worldCoord) {
        float norm = (worldCoord + 40.0f) / 80.0f;
        float clamped = Math.max(0.03f, Math.min(0.97f, norm));
        return origin + (clamped * mapSize);
    }

    private void drawTopCenterContext(
            int screenWidth,
            ClientWorldState worldState,
            HudState hudState,
            VisualEntity selectedTarget
    ) {
        float topY = 18f;

        // 1. Toast celebratorio de Despertar de Skill / World Boss
        if (hudState.hasActiveBanner()) {
            String banner = hudState.bannerText();
            float bw = Math.min(screenWidth - 40f, Math.max(420f, textWidth(banner, 1.75f) + 36f));
            float bx = (screenWidth - bw) * 0.5f;
            drawPanel(bx, topY, bw, 40f, 0.22f, 0.10f, 0.30f, 0.94f, 1.00f, 0.82f, 0.24f, 1.0f);
            float tx = bx + (bw - textWidth(banner, 1.75f)) * 0.5f;
            drawText(tx, topY + 13f, 1.75f, banner, 1.0f, 0.92f, 0.42f, 1.0f);
            topY += 48f;
        }

        // 2. Prioriza o Alvo Selecionado por Clique (Target Lock) ou o Monstro mais proximo
        VisualEntity target = (selectedTarget != null && selectedTarget.hasVitals())
                ? selectedTarget
                : worldState.findNearestMonster(16.0f);
        if (target != null && target.hasVitals()) {
            boolean isBoss = target.isBoss();
            boolean isLocked = selectedTarget != null && selectedTarget.entityId().equals(target.entityId());
            float w = isBoss ? 396f : 296f;
            float h = isBoss ? 60f : 54f;
            float x = (screenWidth - w) * 0.5f;
            if (isBoss) {
                drawPanel(x, topY, w, h, 0.14f, 0.04f, 0.08f, 0.92f, 1.00f, 0.80f, 0.22f, 1.0f);
            } else {
                drawPanel(x, topY, w, h, 0.08f, 0.05f, 0.08f, 0.90f,
                        isLocked ? 0.98f : 0.84f, isLocked ? 0.76f : 0.28f, 0.24f, 0.95f);
            }

            String prefix = isBoss ? "[WORLD BOSS] " : (isLocked ? "[ALVO] " : "");
            String label = prefix + HudState.sanitizeAscii(target.name()).toUpperCase()
                    + "   " + target.currentHp() + " / " + target.maxHp();
            drawText(x + 12f, topY + 9f, isBoss ? 1.75f : 1.60f, label,
                    1.0f, isBoss ? 0.90f : 0.92f, isBoss ? 0.46f : 0.82f, 1.0f);

            float barX = x + 12f;
            float barY = topY + (isBoss ? 34f : 30f);
            float barW = w - 24f;
            float barH = isBoss ? 16f : 14f;
            drawRect(barX, barY, barW, barH, 0.16f, 0.09f, 0.11f, 0.95f);
            drawRect(barX + 1.5f, barY + 1.5f, (barW - 3f) * target.hpRatio(), barH - 3f,
                    isBoss ? 0.96f : 0.90f, isBoss ? 0.18f : 0.22f, isBoss ? 0.26f : 0.18f, 1.0f);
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

        // Badge CAMERA [V] (3 modos estilo AVATARA)
        float camX = autoX + badgeW + gap;
        String camText = switch (cameraMode) {
            case AVATARA_QUARTER -> "AVATARA";
            case TOP_DOWN_ARCADE -> "TOP-DOWN";
            case FREE_ORBITAL -> "LIVRE 3D";
        };
        boolean isAvataraCam = (cameraMode == OrbitalCamera.Mode.AVATARA_QUARTER);
        drawPanel(camX, y, badgeW, slotSize,
                0.08f, 0.09f, 0.14f, 0.88f,
                isAvataraCam ? 0.96f : 0.48f, isAvataraCam ? 0.78f : 0.72f, isAvataraCam ? 0.28f : 0.96f, 0.94f);
        drawText(camX + 14f, y + 12f, 1.50f, "CAM [V]", 0.94f, 0.94f, 0.88f, 1.0f);
        drawText(camX + 10f, y + 39f, 1.45f, camText,
                isAvataraCam ? 1.0f : 0.58f, isAvataraCam ? 0.84f : 0.86f, isAvataraCam ? 0.30f : 1.0f, 1.0f);
    }

    private void drawModalsAndQuickMenu(
            int screenWidth,
            int screenHeight,
            ClientWorldState worldState,
            HudState hudState,
            AutoCombatController autoCombat,
            HudModalManager modalManager,
            float mouseX,
            float mouseY
    ) {
        List<HudModalManager.UiButton> buttons = modalManager.buildButtons(screenWidth, screenHeight);

        // 1. Sempre desenha os 5 botoes rapidos ([C] AVATAR, [I] FORJA, [M] MERCADO, [B] AUTO, [V] CAM)
        HudModalManager.ModalType active = modalManager.activeModal();
        int quickCount = Math.min(HudModalManager.QUICK_BUTTON_COUNT, buttons.size());
        for (int i = 0; i < quickCount; i++) {
            HudModalManager.UiButton b = buttons.get(i);
            boolean selected = (i == 0 && active == HudModalManager.ModalType.CLASSES)
                    || (i == 1 && active == HudModalManager.ModalType.FORGE)
                    || (i == 2 && active == HudModalManager.ModalType.MARKET)
                    || (i == 3 && autoCombat.isEnabled());
            boolean hover = b.contains(mouseX, mouseY);
            drawUiButton(b, hover, selected);
        }

        if (active == HudModalManager.ModalType.NONE) {
            return;
        }

        // Fundo escurecido atras do modal
        drawRect(0f, 0f, screenWidth, screenHeight, 0.02f, 0.02f, 0.05f, 0.52f);

        float mx = (screenWidth - HudModalManager.MODAL_W) * 0.5f;
        float my = (screenHeight - HudModalManager.MODAL_H) * 0.5f;
        drawPanel(mx, my, HudModalManager.MODAL_W, HudModalManager.MODAL_H,
                0.05f, 0.06f, 0.10f, 0.97f,
                0.94f, 0.78f, 0.30f, 0.98f);
        drawRect(mx + 2f, my + 2f, HudModalManager.MODAL_W - 4f, 44f, 0.12f, 0.10f, 0.06f, 0.96f);

        switch (active) {
            case CLASSES -> {
                drawText(mx + 18f, my + 15f, 1.75f, "AVATARES & CLASSES   (ATUAL: " + hudState.playerClassLabel() + ")",
                        1.0f, 0.88f, 0.46f, 1.0f);
                drawClassRow(mx, my + 58f, "GUERREIRO  [CAVALEIRO DE ACO]", "+20% Dano Fisico  |  +30 HP Max  |  Espada & Escudo", "Livre (Nv.1)", 0.96f, 0.48f, 0.42f);
                drawClassRow(mx, my + 128f, "ARCANISTA  [MAGO DE BATALHA]", "+28% Dano Total  |  +15 HP Max  |  Cajado & Grimorio", "Combate Nv.2 ou 1 Skill", 0.76f, 0.54f, 1.0f);
                drawClassRow(mx, my + 198f, "MINERADOR  [EXPLORADOR SOMBRIO]", "+2 Aco Sombrio extra/coleta  |  +10 HP  |  Laminas Duplas", "Livre (Nv.1)", 0.52f, 0.82f, 1.0f);
                drawClassRow(mx, my + 268f, "FERREIRO  [MESTRE DA BIGORNA]", "+15% Refino  |  Forja Armas NFT/UUID  |  Machado 2M", "Miner. Nv.2 ou 6 Aco", 0.42f, 0.96f, 0.76f);
                drawClassRow(mx, my + 338f, "FERREIRO LENDARIO  [OVERGEARED]", "+25% Dano | +50 HP | +20% Refino | Armadura Dourada", "Arma +5 ou Skill Mitica", 1.0f, 0.82f, 0.22f);
            }
            case FORGE -> {
                Packet.PlayerProgression prog = worldState.progression();
                int ore = prog != null ? prog.oreBalance() : 0;
                int effLv = prog != null ? Math.max(prog.combatLevel(), prog.miningLevel()) : 1;
                drawText(mx + 18f, my + 15f, 1.80f, "FORJA & MOCHILA   (ACO SOMBRIO: " + ore + ")",
                        1.0f, 0.88f, 0.46f, 1.0f);

                drawPanel(mx + 22f, my + 62f, HudModalManager.MODAL_W - 44f, 108f,
                        0.08f, 0.09f, 0.14f, 0.94f, 0.58f, 0.50f, 0.28f, 0.85f);
                drawText(mx + 34f, my + 76f, 1.55f, "EQUIPADA: " + modalManager.equippedWeaponText(), 0.98f, 0.88f, 0.46f, 1.0f);
                drawText(mx + 34f, my + 106f, 1.55f, "MOCHILA : " + modalManager.stashedWeaponText(), 0.68f, 0.94f, 1.0f, 1.0f);
                drawText(mx + 34f, my + 138f, 1.32f, "AVATAR: " + hudState.playerClassLabel() + "  (Ferreiros forjam armas com UUID global)",
                        0.76f, 0.82f, 0.90f, 0.95f);

                boolean canSell = effLv >= modalManager.minMarketSellLevel();
                String sellHeader = canSell
                        ? "ANUNCIAR ARMA DA MOCHILA NO MERCADO GLOBAL (LIBERADO NV." + effLv + ")"
                        : "VENDA NO MERCADO BLOQUEADA: EXIGE NV." + modalManager.minMarketSellLevel() + " (COMBATE OU MINERACAO)";
                drawText(mx + 22f, my + 258f, 1.35f, sellHeader,
                        canSell ? 0.46f : 0.98f, canSell ? 0.96f : 0.46f, canSell ? 0.58f : 0.42f, 1.0f);

                drawPanel(mx + 74f, my + 292f, 108f, 38f, 0.08f, 0.09f, 0.13f, 0.95f, 0.68f, 0.56f, 0.26f, 0.90f);
                drawText(mx + 92f, my + 304f, 1.65f, modalManager.sellPriceOre() + " ACO", 1.0f, 0.92f, 0.42f, 1.0f);

                drawText(mx + 22f, my + 356f, 1.28f, "Dica: O Bau do Rei Goblin tambem dropa armas negociaveis para qualquer classe!",
                        0.78f, 0.82f, 0.90f, 0.92f);
            }
            case MARKET -> {
                Packet.PlayerProgression prog = worldState.progression();
                int ore = prog != null ? prog.oreBalance() : 0;
                drawText(mx + 18f, my + 15f, 1.80f, "MERCADO GLOBAL DE ACO SOMBRIO   (SALDO: " + ore + ")",
                        1.0f, 0.88f, 0.46f, 1.0f);
                drawText(mx + 22f, my + 54f, 1.30f, "Jogadores Nv." + modalManager.minMarketSellLevel()
                                + "+ podem anunciar armas da mochila em [I] FORJA.",
                        0.78f, 0.84f, 0.94f, 0.95f);

                List<HudModalManager.MarketItem> items = modalManager.marketItems();
                if (items.isEmpty()) {
                    drawPanel(mx + 22f, my + 96f, HudModalManager.MODAL_W - 44f, 118f,
                            0.08f, 0.09f, 0.14f, 0.92f, 0.52f, 0.44f, 0.24f, 0.80f);
                    drawText(mx + 44f, my + 132f, 1.55f, "Nenhum item listado no momento.", 0.92f, 0.92f, 0.95f, 0.95f);
                    drawText(mx + 44f, my + 162f, 1.35f, "Ferreiros ou cacadores do Rei Goblin Nv." + modalManager.minMarketSellLevel()
                            + "+ podem vender em [I]!", 0.78f, 0.84f, 0.92f, 0.90f);
                } else {
                    int maxRows = Math.min(5, items.size());
                    float rowY = my + 82f;
                    float rowH = 58f;
                    for (int i = 0; i < maxRows; i++) {
                        HudModalManager.MarketItem item = items.get(i);
                        float ry = rowY + (i * rowH);
                        drawPanel(mx + 22f, ry, HudModalManager.MODAL_W - 44f, 50f,
                                0.09f, 0.10f, 0.15f, 0.94f, 0.68f, 0.56f, 0.26f, 0.88f);
                        String title = "#" + item.id() + " [" + item.rarity() + "] " + item.name() + " (+" + item.bonusAtk() + " ATK)";
                        drawText(mx + 32f, ry + 8f, 1.45f, HudState.sanitizeAscii(title), 1.0f, 0.90f, 0.46f, 1.0f);
                        String sub = "Preco: " + item.priceOre() + " Aco   |   Vendedor: " + item.sellerName();
                        drawText(mx + 32f, ry + 29f, 1.28f, HudState.sanitizeAscii(sub), 0.76f, 0.86f, 1.0f, 0.95f);
                    }
                }
            }
            case NONE -> {
            }
        }

        // Desenha todos os botoes internos do modal
        for (int i = quickCount; i < buttons.size(); i++) {
            HudModalManager.UiButton b = buttons.get(i);
            boolean hover = b.contains(mouseX, mouseY);
            drawUiButton(b, hover, false);
        }
    }

    private void drawClassRow(float mx, float ry, String title, String bonus, String req, float r, float g, float b) {
        drawPanel(mx + 22f, ry, HudModalManager.MODAL_W - 44f, 62f,
                0.08f, 0.09f, 0.14f, 0.94f, r * 0.78f, g * 0.78f, b * 0.78f, 0.90f);
        drawText(mx + 34f, ry + 7f, 1.42f, title, r, g, b, 1.0f);
        drawText(mx + 34f, ry + 26f, 1.22f, bonus, 0.92f, 0.95f, 0.98f, 0.95f);
        drawText(mx + 34f, ry + 44f, 1.18f, "Requisito: " + req, 0.76f, 0.80f, 0.88f, 0.90f);
    }

    private void drawUiButton(HudModalManager.UiButton b, boolean hover, boolean active) {
        float bgR = active ? 0.22f : (hover ? 0.19f : 0.08f);
        float bgG = active ? 0.24f : (hover ? 0.17f : 0.09f);
        float bgB = active ? 0.10f : (hover ? 0.10f : 0.14f);
        float bdR = active ? 1.00f : (hover ? 0.98f : 0.76f);
        float bdG = active ? 0.84f : (hover ? 0.82f : 0.62f);
        float bdB = active ? 0.26f : (hover ? 0.32f : 0.28f);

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
