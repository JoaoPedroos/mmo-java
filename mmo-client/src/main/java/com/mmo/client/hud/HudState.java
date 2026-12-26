package com.mmo.client.hud;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Estado puramente visual da HUD in-game (headless, 100% testavel sem OpenGL).
 * Mantem log de eventos, cooldown visual dos slots da hotbar, banner de Despertar/World Boss
 * e numeros flutuantes de dano 3D -> 2D.
 */
public final class HudState {

    public enum LogKind {
        SYSTEM,
        COMBAT,
        MINING,
        BLACKSMITH,
        AWAKEN,
        CHAT
    }

    public record LogEntry(LogKind kind, String text) {
    }

    public static final class FloatingText {
        private final float worldX;
        private final float worldY;
        private final float worldZ;
        private final String text;
        private final float r;
        private final float g;
        private final float b;
        private final float duration;
        private float elapsed;

        public FloatingText(float worldX, float worldY, float worldZ, String text, float r, float g, float b, float duration) {
            this.worldX = worldX;
            this.worldY = worldY;
            this.worldZ = worldZ;
            this.text = text;
            this.r = r;
            this.g = g;
            this.b = b;
            this.duration = duration;
        }

        public float worldX() {
            return worldX;
        }

        public float currentWorldY() {
            return worldY + (progress() * 1.15f);
        }

        public float worldZ() {
            return worldZ;
        }

        public String text() {
            return text;
        }

        public float r() {
            return r;
        }

        public float g() {
            return g;
        }

        public float b() {
            return b;
        }

        public float alpha() {
            float p = progress();
            return Math.max(0.0f, 1.0f - (p * p));
        }

        public float progress() {
            return Math.min(1.0f, elapsed / duration);
        }

        boolean advanceAndCheckExpired(float deltaTime) {
            elapsed += deltaTime;
            return elapsed >= duration;
        }
    }

    public static final int MAX_LOG_ENTRIES = 6;
    public static final int MAX_FLOATING_TEXTS = 24;
    public static final float HEAL_COOLDOWN_SECONDS = 8.0f;
    private static final int MAX_TRACKED_SKILLS = 64;
    private static final float BANNER_DURATION_SECONDS = 4.0f;
    private static final float DEFAULT_FLOATING_DURATION = 1.10f;

    private final Deque<LogEntry> logEntries = new ArrayDeque<>(MAX_LOG_ENTRIES + 1);
    private final List<LogEntry> logSnapshot = new ArrayList<>(MAX_LOG_ENTRIES);
    private final List<FloatingText> floatingTexts = new ArrayList<>(MAX_FLOATING_TEXTS);
    private final float[] skillCooldownRemaining = new float[MAX_TRACKED_SKILLS];
    private final float[] skillCooldownTotal = new float[MAX_TRACKED_SKILLS];

    private float healCooldownRemaining = 0.0f;
    private String bannerText = "";
    private float bannerTimer = 0.0f;
    private String playerClassLabel = "APRENDIZ";
    private boolean chatActive = false;
    private String chatInputText = "";

    public void setChatInput(boolean active, String text) {
        this.chatActive = active;
        this.chatInputText = text != null ? sanitizeAscii(text) : "";
    }

    public boolean isChatActive() {
        return chatActive;
    }

    public String chatInputText() {
        return chatInputText;
    }

    public String playerClassLabel() {
        return playerClassLabel;
    }

    public void pushLog(LogKind kind, String text) {
        if (kind == null || text == null || text.isBlank()) {
            return;
        }
        String sanitized = sanitizeAscii(text);
        if (logEntries.size() >= MAX_LOG_ENTRIES) {
            logEntries.pollFirst();
        }
        logEntries.addLast(new LogEntry(kind, sanitized));
        rebuildSnapshot();

        if (kind == LogKind.AWAKEN) {
            this.bannerText = sanitized;
            this.bannerTimer = BANNER_DURATION_SECONDS;
        }
    }

    public void recordServerMessage(String sender, String message) {
        if (message == null || message.isBlank()) {
            return;
        }
        if (message.startsWith("[MERCADO_SYNC]") || message.startsWith("[MOCHILA]")) {
            return;
        }
        updateClassLabelFromMessage(message);
        LogKind kind;
        if (message.contains("[DESPERTAR") || message.contains("[WORLD BOSS]")) {
            kind = LogKind.AWAKEN;
        } else if (message.contains("[CURA]")) {
            triggerHealCooldown();
            kind = LogKind.BLACKSMITH;
        } else if (message.contains("[BAU BOSS]") || message.contains("[FERREIRO]")
                || message.contains("[FORJA]") || message.contains("[MERCADO]")) {
            kind = LogKind.BLACKSMITH;
        } else if (message.contains("[CLASSE]")) {
            kind = LogKind.SYSTEM;
        } else if (message.contains("[MINERACAO]") || message.contains("Mineracao")) {
            kind = LogKind.MINING;
        } else if ("Sistema".equalsIgnoreCase(sender)) {
            kind = LogKind.SYSTEM;
        } else {
            kind = LogKind.CHAT;
        }
        String line = "Sistema".equalsIgnoreCase(sender) ? message : (sender + ": " + message);
        pushLog(kind, line);
    }

    private void updateClassLabelFromMessage(String message) {
        String marker = "[CLASSE] Agora voce e ";
        int idx = message.indexOf(marker);
        if (idx >= 0) {
            int start = idx + marker.length();
            int end = message.indexOf('!', start);
            if (end > start) {
                this.playerClassLabel = sanitizeAscii(message.substring(start, end)).toUpperCase(java.util.Locale.ROOT);
            }
            return;
        }
        String currentMarker = "[CLASSE] Atual: ";
        int curIdx = message.indexOf(currentMarker);
        if (curIdx >= 0) {
            int start = curIdx + currentMarker.length();
            int end = message.indexOf(" |", start);
            if (end > start) {
                this.playerClassLabel = sanitizeAscii(message.substring(start, end)).toUpperCase(java.util.Locale.ROOT);
            }
            return;
        }
        String saveMarker = "[SAVE] ";
        if (message.startsWith(saveMarker)) {
            int nvIdx = message.indexOf(" Nv.");
            if (nvIdx > saveMarker.length()) {
                this.playerClassLabel = sanitizeAscii(message.substring(saveMarker.length(), nvIdx)).toUpperCase(java.util.Locale.ROOT);
            }
        }
    }

    /**
     * Calcula o Poder de Combate (CP / PODER) estilo AVATARA / MIR4 com base na progressao real do heroi.
     */
    public static int computeCombatPower(
            com.mmo.shared.protocol.Packet.PlayerProgression prog,
            String classLabel,
            int maxHp
    ) {
        int combatLv = prog != null ? prog.combatLevel() : 1;
        int miningLv = prog != null ? prog.miningLevel() : 1;
        int refineLv = prog != null ? prog.weaponRefineLevel() : 0;
        int atk = prog != null ? prog.totalAttackDamage() : 25;
        int skills = prog != null ? prog.unlockedSkillIds().size() : 1;
        int hp = Math.max(200, maxHp);

        String cls = classLabel != null ? classLabel : "APRENDIZ";
        int classBonus = 0;
        if (cls.contains("LENDARIO")) {
            classBonus = 650;
        } else if (cls.contains("ARCANISTA") || cls.contains("GUERREIRO") || cls.contains("FERREIRO")) {
            classBonus = 220;
        } else if (cls.contains("MINERADOR")) {
            classBonus = 160;
        }

        return (combatLv * 90) + (miningLv * 45) + (refineLv * 140) + (atk * 14) + (skills * 165) + (hp / 2) + classBonus;
    }

    /**
     * Retorna o objetivo atual da Jornada (Quest Tracker estilo AVATARA) guiando o jogador passo a passo.
     */
    public static String[] computeActiveQuestLines(
            com.mmo.shared.protocol.Packet.PlayerProgression prog,
            String classLabel
    ) {
        String cls = classLabel != null ? classLabel : "APRENDIZ";
        int combatLv = prog != null ? prog.combatLevel() : 1;
        int miningLv = prog != null ? prog.miningLevel() : 1;
        int ore = prog != null ? prog.oreBalance() : 0;
        int refine = prog != null ? prog.weaponRefineLevel() : 0;
        int skills = prog != null ? prog.unlockedSkillIds().size() : 1;

        if ("APRENDIZ".equals(cls)) {
            return new String[]{
                    "1. DESPERTAR DE AVATAR",
                    "Abra [C] AVATAR e escolha sua 1a Classe!"
            };
        }
        if (ore < 3 && miningLv < 2) {
            return new String[]{
                    "2. CORRIDA DO ACO SOMBRIO",
                    "Va a Mina (Oeste) e minere Aco Sombrio [E]"
            };
        }
        if (refine < 1) {
            return new String[]{
                    "3. TEMPERA NA FORJA",
                    "Refine sua arma +1 no Mestre Ferreiro [E]"
            };
        }
        if (combatLv < 2) {
            return new String[]{
                    "4. CACA AOS GOBLINS",
                    "Derrote Goblins a Leste para Nv.2 (libera Mercado)"
            };
        }
        if (skills <= 1) {
            return new String[]{
                    "5. O REI GOBLIN (WORLD BOSS)",
                    "Derrote o Rei Goblin (24,-22) e abra o Bau [E]!"
            };
        }
        return new String[]{
                "6. LENDA OVERGEARED",
                "Forje/negocie em [I]/[M] rumo a Arma +5!"
        };
    }

    public void triggerHealCooldown() {
        this.healCooldownRemaining = HEAL_COOLDOWN_SECONDS;
    }

    public boolean isHealReady() {
        return healCooldownRemaining <= 0.0f;
    }

    public float healCooldownRemaining() {
        return healCooldownRemaining;
    }

    public float healCooldownRatio() {
        if (healCooldownRemaining <= 0.0f) {
            return 0.0f;
        }
        return Math.min(1.0f, healCooldownRemaining / HEAL_COOLDOWN_SECONDS);
    }

    public void spawnFloatingText(float worldX, float worldY, float worldZ, String text, float r, float g, float b) {
        if (text == null || text.isBlank() || !Float.isFinite(worldX) || !Float.isFinite(worldY) || !Float.isFinite(worldZ)) {
            return;
        }
        if (floatingTexts.size() >= MAX_FLOATING_TEXTS) {
            floatingTexts.remove(0);
        }
        floatingTexts.add(new FloatingText(
                worldX,
                worldY,
                worldZ,
                sanitizeAscii(text),
                r,
                g,
                b,
                DEFAULT_FLOATING_DURATION
        ));
    }

    public List<FloatingText> floatingTexts() {
        return floatingTexts;
    }

    public void triggerSkillCooldown(short skillId) {
        if (skillId < 0 || skillId >= MAX_TRACKED_SKILLS) {
            return;
        }
        float duration = ClientSkillMeta.of(skillId).cooldownSeconds();
        skillCooldownTotal[skillId] = duration;
        skillCooldownRemaining[skillId] = duration;
    }

    public boolean isSkillReady(short skillId) {
        if (skillId < 0 || skillId >= MAX_TRACKED_SKILLS) {
            return false;
        }
        return skillCooldownRemaining[skillId] <= 0.0f;
    }

    public float skillCooldownRatio(short skillId) {
        if (skillId < 0 || skillId >= MAX_TRACKED_SKILLS) {
            return 0.0f;
        }
        float total = skillCooldownTotal[skillId];
        if (total <= 0.0f || skillCooldownRemaining[skillId] <= 0.0f) {
            return 0.0f;
        }
        return Math.min(1.0f, skillCooldownRemaining[skillId] / total);
    }

    public float skillCooldownRemaining(short skillId) {
        if (skillId < 0 || skillId >= MAX_TRACKED_SKILLS) {
            return 0.0f;
        }
        return skillCooldownRemaining[skillId];
    }

    public void update(float deltaTime) {
        if (!Float.isFinite(deltaTime) || deltaTime <= 0.0f) {
            return;
        }
        for (int i = 0; i < MAX_TRACKED_SKILLS; i++) {
            if (skillCooldownRemaining[i] > 0.0f) {
                skillCooldownRemaining[i] = Math.max(0.0f, skillCooldownRemaining[i] - deltaTime);
            }
        }
        if (healCooldownRemaining > 0.0f) {
            healCooldownRemaining = Math.max(0.0f, healCooldownRemaining - deltaTime);
        }
        if (bannerTimer > 0.0f) {
            bannerTimer = Math.max(0.0f, bannerTimer - deltaTime);
        }
        for (int i = floatingTexts.size() - 1; i >= 0; i--) {
            if (floatingTexts.get(i).advanceAndCheckExpired(deltaTime)) {
                floatingTexts.remove(i);
            }
        }
    }

    public List<LogEntry> logEntries() {
        return logSnapshot;
    }

    public boolean hasActiveBanner() {
        return bannerTimer > 0.0f && !bannerText.isEmpty();
    }

    public String bannerText() {
        return bannerText;
    }

    private void rebuildSnapshot() {
        logSnapshot.clear();
        logSnapshot.addAll(logEntries);
    }

    /**
     * STBEasyFont suporta ASCII imprimivel (32..126); converte acentos comuns de forma limpa.
     */
    public static String sanitizeAscii(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            char mapped = switch (c) {
                case 'á', 'à', 'ã', 'â' -> 'a';
                case 'Á', 'À', 'Ã', 'Â' -> 'A';
                case 'é', 'ê' -> 'e';
                case 'É', 'Ê' -> 'E';
                case 'í' -> 'i';
                case 'Í' -> 'I';
                case 'ó', 'ô', 'õ' -> 'o';
                case 'Ó', 'Ô', 'Õ' -> 'O';
                case 'ú' -> 'u';
                case 'Ú' -> 'U';
                case 'ç' -> 'c';
                case 'Ç' -> 'C';
                default -> (c >= 32 && c <= 126) ? c : '?';
            };
            sb.append(mapped);
        }
        return sb.toString();
    }
}
