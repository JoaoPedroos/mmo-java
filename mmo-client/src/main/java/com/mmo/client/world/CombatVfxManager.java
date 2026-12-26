package com.mmo.client.world;

/**
 * Gerenciador headless e livre de alocacoes (pool fixo pre-alocado) para efeitos visuais 3D
 * de combate, skills, cura e ascensao de Avatar/Classe estilo AVATARA.
 */
public final class CombatVfxManager {

    public enum VfxStyle {
        GOLD_SLASH,
        ARCANE_BURST,
        EMERALD_HEAL,
        CRIMSON_BOSS
    }

    public static final class VfxSlot {
        private boolean active;
        private VfxStyle style = VfxStyle.GOLD_SLASH;
        private float x;
        private float y;
        private float z;
        private float startScale;
        private float endScale;
        private float duration;
        private float elapsed;
        private float spinSpeed;
        private float yaw;

        public boolean isActive() {
            return active;
        }

        public VfxStyle style() {
            return style;
        }

        public float x() {
            return x;
        }

        public float currentY() {
            float p = progress();
            return style == VfxStyle.EMERALD_HEAL ? (y + p * 0.95f) : (y + p * 0.14f);
        }

        public float z() {
            return z;
        }

        public float currentScale() {
            float p = progress();
            // Ease-out expansion
            float eased = 1.0f - ((1.0f - p) * (1.0f - p));
            return startScale + (endScale - startScale) * eased;
        }

        public float yaw() {
            return yaw;
        }

        public float progress() {
            return duration <= 0f ? 1f : Math.min(1f, elapsed / duration);
        }
    }

    public static final int MAX_SLOTS = 24;

    private final VfxSlot[] slots = new VfxSlot[MAX_SLOTS];
    private int cursor = 0;

    public CombatVfxManager() {
        for (int i = 0; i < MAX_SLOTS; i++) {
            slots[i] = new VfxSlot();
        }
    }

    public void spawn(
            VfxStyle style,
            float x,
            float y,
            float z,
            float startScale,
            float endScale,
            float durationSeconds,
            float spinSpeed
    ) {
        if (style == null || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) || durationSeconds <= 0f) {
            return;
        }
        VfxSlot slot = slots[cursor];
        cursor = (cursor + 1) % MAX_SLOTS;

        slot.active = true;
        slot.style = style;
        slot.x = x;
        slot.y = y;
        slot.z = z;
        slot.startScale = startScale;
        slot.endScale = endScale;
        slot.duration = durationSeconds;
        slot.elapsed = 0.0f;
        slot.spinSpeed = spinSpeed;
        slot.yaw = (cursor * 0.85f);
    }

    public void update(float deltaTime) {
        if (!Float.isFinite(deltaTime) || deltaTime <= 0f) {
            return;
        }
        for (int i = 0; i < MAX_SLOTS; i++) {
            VfxSlot s = slots[i];
            if (!s.active) {
                continue;
            }
            s.elapsed += deltaTime;
            s.yaw += s.spinSpeed * deltaTime;
            if (s.elapsed >= s.duration) {
                s.active = false;
            }
        }
    }

    public int activeCount() {
        int c = 0;
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (slots[i].active) {
                c++;
            }
        }
        return c;
    }

    public VfxSlot slotAt(int index) {
        return slots[index];
    }
}
