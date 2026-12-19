package com.mmo.client.hud;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Estado puramente visual da HUD in-game (headless, 100% testavel sem OpenGL).
 * Mantem log de eventos, cooldown visual dos slots da hotbar e banner de Despertar de Skill.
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

    public static final int MAX_LOG_ENTRIES = 6;
    private static final int MAX_TRACKED_SKILLS = 64;
    private static final float BANNER_DURATION_SECONDS = 4.0f;

    private final Deque<LogEntry> logEntries = new ArrayDeque<>(MAX_LOG_ENTRIES + 1);
    private final List<LogEntry> logSnapshot = new ArrayList<>(MAX_LOG_ENTRIES);
    private final float[] skillCooldownRemaining = new float[MAX_TRACKED_SKILLS];
    private final float[] skillCooldownTotal = new float[MAX_TRACKED_SKILLS];

    private String bannerText = "";
    private float bannerTimer = 0.0f;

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
        LogKind kind;
        if (message.contains("[DESPERTAR")) {
            kind = LogKind.AWAKEN;
        } else if (message.contains("[MINERACAO]") || message.contains("Mineracao")) {
            kind = LogKind.MINING;
        } else if (message.contains("[FERREIRO]")) {
            kind = LogKind.BLACKSMITH;
        } else if ("Sistema".equalsIgnoreCase(sender)) {
            kind = LogKind.SYSTEM;
        } else {
            kind = LogKind.CHAT;
        }
        String line = "Sistema".equalsIgnoreCase(sender) ? message : (sender + ": " + message);
        pushLog(kind, line);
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
        if (bannerTimer > 0.0f) {
            bannerTimer = Math.max(0.0f, bannerTimer - deltaTime);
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
