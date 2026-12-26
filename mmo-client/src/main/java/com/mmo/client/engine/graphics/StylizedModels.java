package com.mmo.client.engine.graphics;

import java.util.Arrays;

/**
 * Fabrica headless de modelos 3D low-poly compostos estilo Avatara / Arcade.
 *
 * Cada modelo combina multiplas caixas/partes em uma unica {@link MeshData}
 * com normais unitarias por face, resultando em apenas 1 draw call por entidade.
 * Frente dos personagens aponta para +Z (alinhado ao yaw = atan2(dx, dz) do servidor).
 */
public final class StylizedModels {

    private StylizedModels() {
    }

    /**
     * Terreno estilizado de planicie iniciante em Y = 0 com trilhas de terra e borda da arena.
     */
    public static MeshData createStarterTerrain(int halfExtentTiles, float tileSize) {
        if (halfExtentTiles <= 0 || !Float.isFinite(tileSize) || tileSize <= 0f) {
            throw new IllegalArgumentException("Parametros de terreno invalidos.");
        }

        int tilesPerSide = halfExtentTiles * 2;
        Builder b = new Builder(tilesPerSide * tilesPerSide * 6);

        for (int gx = -halfExtentTiles; gx < halfExtentTiles; gx++) {
            for (int gz = -halfExtentTiles; gz < halfExtentTiles; gz++) {
                float x0 = gx * tileSize;
                float x1 = x0 + tileSize;
                float z0 = gz * tileSize;
                float z1 = z0 + tileSize;

                float cx = x0 + (tileSize * 0.5f);
                float cz = z0 + (tileSize * 0.5f);
                boolean border = gx == -halfExtentTiles || gx == halfExtentTiles - 1
                        || gz == -halfExtentTiles || gz == halfExtentTiles - 1;
                boolean crossPath = Math.abs(gx) <= 0 || Math.abs(gz) <= 0;
                float distVillageSq = ((cx + 1.0f) * (cx + 1.0f)) + ((cz + 1.0f) * (cz + 1.0f));
                boolean villagePlaza = distVillageSq <= 7.2f * 7.2f;
                float distBossSq = ((cx - 24.0f) * (cx - 24.0f)) + ((cz + 22.0f) * (cz + 22.0f));
                boolean bossArena = distBossSq <= 8.5f * 8.5f;
                boolean bossArenaRing = bossArena && distBossSq >= 6.8f * 6.8f;
                boolean checker = ((gx + gz) & 1) == 0;

                float r;
                float g;
                float bl;
                if (border) {
                    // Borda de pedra escura delimitando os limites do mapa (-40..+40)
                    r = 0.34f;
                    g = 0.36f;
                    bl = 0.39f;
                } else if (bossArenaRing) {
                    // Anel de pedra vulcanica avermelhada marcando a Arena do World Boss
                    r = checker ? 0.52f : 0.44f;
                    g = checker ? 0.20f : 0.17f;
                    bl = checker ? 0.22f : 0.19f;
                } else if (bossArena) {
                    // Piso de ardosia sombria da Arena do Rei Goblin
                    r = checker ? 0.30f : 0.26f;
                    g = checker ? 0.28f : 0.24f;
                    bl = checker ? 0.32f : 0.28f;
                } else if (villagePlaza) {
                    // Praca de pedra clara da Vila Inicial (Spawn + Ferreiro)
                    r = checker ? 0.72f : 0.67f;
                    g = checker ? 0.68f : 0.63f;
                    bl = checker ? 0.58f : 0.54f;
                } else if (crossPath) {
                    // Trilhas de terra batida nos eixos centrais
                    r = checker ? 0.64f : 0.59f;
                    g = checker ? 0.53f : 0.49f;
                    bl = checker ? 0.37f : 0.34f;
                } else {
                    // Grama vibrante em tabuleiro suave estilo Avatara/Ragnarok
                    r = checker ? 0.33f : 0.28f;
                    g = checker ? 0.62f : 0.56f;
                    bl = checker ? 0.27f : 0.24f;
                }

                b.addQuad(
                        x0, 0f, z1,
                        x1, 0f, z1,
                        x1, 0f, z0,
                        x0, 0f, z0,
                        r, g, bl,
                        0f, 1f, 0f
                );
            }
        }
        return b.build();
    }

    /**
     * Sombra circular de contato em Y = 0.025 para ancorar visualmente personagens e mobs.
     */
    public static MeshData createContactShadow(float radius) {
        if (!Float.isFinite(radius) || radius <= 0f) {
            throw new IllegalArgumentException("Raio da sombra deve ser positivo.");
        }
        int segments = 16;
        Builder b = new Builder(segments * 3);
        float y = 0.025f;
        float r = 0.14f;
        float g = 0.20f;
        float bl = 0.16f;

        for (int i = 0; i < segments; i++) {
            double a0 = (Math.PI * 2.0 * i) / segments;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segments;
            float x0 = (float) Math.cos(a0) * radius;
            float z0 = (float) Math.sin(a0) * radius;
            float x1 = (float) Math.cos(a1) * radius;
            float z1 = (float) Math.sin(a1) * radius;

            b.addTriangle(
                    0f, y, 0f,
                    x1, y, z1,
                    x0, y, z0,
                    r, g, bl,
                    0f, 1f, 0f
            );
        }
        return b.build();
    }

    /**
     * Modelo estilizado de Heroi (jogador local azul-real / jogador remoto dourado-ambar)
     * com armadura, ombreiras, capa nas costas (-Z), elmo/olhos voltados para +Z, espada e escudo.
     */
    public static MeshData createHeroMesh(boolean localPlayer) {
        Builder b = new Builder(16 * 36);

        float armorR = localPlayer ? 0.20f : 0.90f;
        float armorG = localPlayer ? 0.56f : 0.64f;
        float armorB = localPlayer ? 0.92f : 0.18f;

        float capeR = localPlayer ? 0.78f : 0.55f;
        float capeG = localPlayer ? 0.18f : 0.20f;
        float capeB = localPlayer ? 0.22f : 0.65f;

        // Botas e pernas
        b.addBox(-0.18f, 0.0f, 0.0f, 0.22f, 0.58f, 0.26f, 0.24f, 0.22f, 0.26f);
        b.addBox(0.18f, 0.0f, 0.0f, 0.22f, 0.58f, 0.26f, 0.24f, 0.22f, 0.26f);

        // Cintura / cinto dourado
        b.addBox(0.0f, 0.54f, 0.0f, 0.66f, 0.14f, 0.42f, 0.85f, 0.70f, 0.25f);

        // Peitoral / tunica de armadura
        b.addBox(0.0f, 0.66f, 0.0f, 0.68f, 0.64f, 0.44f, armorR, armorG, armorB);

        // Ombreiras estilizadas
        b.addBox(-0.44f, 1.06f, 0.0f, 0.26f, 0.24f, 0.34f, 0.82f, 0.85f, 0.90f);
        b.addBox(0.44f, 1.06f, 0.0f, 0.26f, 0.24f, 0.34f, 0.82f, 0.85f, 0.90f);

        // Bracos
        b.addBox(-0.44f, 0.66f, 0.04f, 0.18f, 0.42f, 0.20f, armorR * 0.85f, armorG * 0.85f, armorB * 0.85f);
        b.addBox(0.44f, 0.66f, 0.04f, 0.18f, 0.42f, 0.20f, armorR * 0.85f, armorG * 0.85f, armorB * 0.85f);

        // Capa nas costas (-Z)
        b.addBox(0.0f, 0.42f, -0.26f, 0.58f, 0.84f, 0.08f, capeR, capeG, capeB);

        // Cabeca estilizada (proporcao arcade/chibi-heroica)
        b.addBox(0.0f, 1.30f, 0.02f, 0.46f, 0.44f, 0.44f, 0.96f, 0.80f, 0.66f);

        // Elmo / crista no topo
        b.addBox(0.0f, 1.66f, 0.0f, 0.50f, 0.16f, 0.48f, 0.76f, 0.80f, 0.86f);
        b.addBox(0.0f, 1.80f, -0.02f, 0.12f, 0.16f, 0.34f, capeR, capeG, capeB);

        // Olhos voltados para frente (+Z) para leitura imediata de direcao
        b.addBox(-0.11f, 1.48f, 0.25f, 0.07f, 0.07f, 0.04f, 0.12f, 0.15f, 0.20f);
        b.addBox(0.11f, 1.48f, 0.25f, 0.07f, 0.07f, 0.04f, 0.12f, 0.15f, 0.20f);

        // Espada na mao direita (+X, apontada ligeiramente a frente +Z)
        b.addBox(0.50f, 0.72f, 0.22f, 0.08f, 0.10f, 0.24f, 0.52f, 0.34f, 0.18f); // Cabo
        b.addBox(0.50f, 0.74f, 0.34f, 0.24f, 0.08f, 0.08f, 0.90f, 0.74f, 0.24f); // Guarda
        b.addBox(0.50f, 0.74f, 0.72f, 0.08f, 0.12f, 0.70f, 0.88f, 0.93f, 0.98f); // Lamina

        // Escudo na mao esquerda (-X)
        b.addBox(-0.56f, 0.60f, 0.14f, 0.10f, 0.54f, 0.44f, armorR * 0.75f, armorG * 0.75f, armorB * 0.85f);

        return b.build();
    }

    /**
     * Modelo estilizado do Goblin (altura ~1.3u, coerente com data/entities.json):
     * pele verde-esmeralda, orelhas pontudas, olhos amarelos brilhantes (+Z),
     * tanga/colete marrom e clava de madeira na mao direita.
     */
    public static MeshData createGoblinMesh() {
        Builder b = new Builder(13 * 36);

        float skinR = 0.26f;
        float skinG = 0.72f;
        float skinB = 0.24f;

        // Pernas curtas
        b.addBox(-0.14f, 0.0f, 0.0f, 0.16f, 0.34f, 0.18f, skinR * 0.85f, skinG * 0.85f, skinB * 0.85f);
        b.addBox(0.14f, 0.0f, 0.0f, 0.16f, 0.34f, 0.18f, skinR * 0.85f, skinG * 0.85f, skinB * 0.85f);

        // Tronco com colete/tanga marrom
        b.addBox(0.0f, 0.32f, 0.0f, 0.50f, 0.46f, 0.34f, 0.48f, 0.32f, 0.18f);

        // Bracos verdes
        b.addBox(-0.34f, 0.36f, 0.04f, 0.16f, 0.38f, 0.16f, skinR, skinG, skinB);
        b.addBox(0.34f, 0.36f, 0.04f, 0.16f, 0.38f, 0.16f, skinR, skinG, skinB);

        // Cabeca grande estilizada
        b.addBox(0.0f, 0.78f, 0.03f, 0.48f, 0.44f, 0.44f, skinR, skinG, skinB);

        // Orelhas pontudas laterais (silhueta inconfundivel de Goblin!)
        b.addBox(-0.36f, 0.96f, 0.0f, 0.28f, 0.12f, 0.10f, skinR * 0.95f, skinG * 0.95f, skinB * 0.95f);
        b.addBox(0.36f, 0.96f, 0.0f, 0.28f, 0.12f, 0.10f, skinR * 0.95f, skinG * 0.95f, skinB * 0.95f);

        // Nariz pontudo (+Z)
        b.addBox(0.0f, 0.92f, 0.28f, 0.10f, 0.08f, 0.14f, skinR * 0.90f, skinG * 0.90f, skinB * 0.90f);

        // Olhos amarelos brilhantes (+Z)
        b.addBox(-0.11f, 1.02f, 0.26f, 0.09f, 0.08f, 0.04f, 0.98f, 0.88f, 0.16f);
        b.addBox(0.11f, 1.02f, 0.26f, 0.09f, 0.08f, 0.04f, 0.98f, 0.88f, 0.16f);

        // Clava de madeira na mao direita (+X, +Z)
        b.addBox(0.38f, 0.44f, 0.26f, 0.10f, 0.10f, 0.38f, 0.44f, 0.28f, 0.14f);
        b.addBox(0.38f, 0.40f, 0.54f, 0.18f, 0.18f, 0.24f, 0.38f, 0.23f, 0.11f);

        return b.build();
    }

    /**
     * Modelo estilizado de NPC mercador/ferreiro (manto roxo e dourado + cajado).
     */
    public static MeshData createNpcMesh() {
        Builder b = new Builder(7 * 36);
        b.addBox(0.0f, 0.0f, 0.0f, 0.64f, 1.24f, 0.46f, 0.52f, 0.30f, 0.72f); // Manto
        b.addBox(0.0f, 0.58f, 0.0f, 0.68f, 0.12f, 0.50f, 0.88f, 0.72f, 0.26f); // Faixa dourada
        b.addBox(0.0f, 1.24f, 0.02f, 0.44f, 0.42f, 0.42f, 0.95f, 0.80f, 0.66f); // Cabeca
        b.addBox(0.0f, 1.62f, 0.0f, 0.58f, 0.14f, 0.56f, 0.42f, 0.22f, 0.62f); // Aba do chapeu
        b.addBox(0.0f, 1.76f, 0.0f, 0.34f, 0.24f, 0.34f, 0.42f, 0.22f, 0.62f); // Copa do chapeu
        b.addBox(0.46f, 0.0f, 0.14f, 0.08f, 1.68f, 0.08f, 0.48f, 0.30f, 0.16f); // Cajado
        b.addBox(0.46f, 1.66f, 0.14f, 0.18f, 0.18f, 0.18f, 0.98f, 0.84f, 0.32f); // Lanterna
        return b.build();
    }

    /**
     * Pilar de ruina de pedra em camadas com detalhes de musgo (substitui bloco vermelho liso).
     */
    public static MeshData createRuinsPillarMesh() {
        Builder b = new Builder(5 * 36);
        b.addBox(0.0f, 0.0f, 0.0f, 1.70f, 0.45f, 1.70f, 0.54f, 0.56f, 0.58f); // Plinto base
        b.addBox(0.0f, 0.45f, 0.0f, 1.24f, 2.30f, 1.24f, 0.68f, 0.69f, 0.70f); // Fuste principal
        b.addBox(0.0f, 2.75f, 0.0f, 1.60f, 0.42f, 1.60f, 0.58f, 0.60f, 0.62f); // Capitel topo
        b.addBox(0.56f, 0.45f, 0.56f, 0.28f, 0.90f, 0.28f, 0.30f, 0.58f, 0.28f); // Musgo lateral
        b.addBox(-0.40f, 3.17f, 0.20f, 0.62f, 0.14f, 0.54f, 0.32f, 0.60f, 0.28f); // Musgo topo
        return b.build();
    }

    /**
     * Fundo escuro centralizado para barra de HP flutuante 3D (dupla face para qualquer angulo).
     */
    public static MeshData createHealthBarBackground(float width, float height) {
        if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0f || height <= 0f) {
            throw new IllegalArgumentException("Dimensoes da barra de HP devem ser positivas.");
        }
        float hx = width * 0.5f;
        float hy = height * 0.5f;
        Builder b = new Builder(12);
        b.addQuad(-hx, -hy, 0f, hx, -hy, 0f, hx, hy, 0f, -hx, hy, 0f, 0.10f, 0.11f, 0.13f, 0f, 0f, 1f);
        b.addQuad(hx, -hy, 0f, -hx, -hy, 0f, -hx, hy, 0f, hx, hy, 0f, 0.10f, 0.11f, 0.13f, 0f, 0f, -1f);
        return b.build();
    }

    /**
     * Preenchimento da barra de HP ancorado na esquerda (X = 0..width) para escalar por hpRatio.
     */
    public static MeshData createHealthBarFill(float width, float height, float r, float g, float bl) {
        if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0f || height <= 0f) {
            throw new IllegalArgumentException("Dimensoes da barra de HP devem ser positivas.");
        }
        float hy = height * 0.5f;
        Builder b = new Builder(12);
        b.addQuad(0f, -hy, 0.01f, width, -hy, 0.01f, width, hy, 0.01f, 0f, hy, 0.01f, r, g, bl, 0f, 0f, 1f);
        b.addQuad(width, -hy, -0.01f, 0f, -hy, -0.01f, 0f, hy, -0.01f, width, hy, -0.01f, r, g, bl, 0f, 0f, -1f);
        return b.build();
    }

    /**
     * Veio de Aco Sombrio (RESOURCE_NODE): rocha escura de obsidiana com cristais azul-violeta brilhantes.
     */
    public static MeshData createOreVeinMesh() {
        Builder b = new Builder(7 * 36);
        // Base rochosa escura
        b.addBox(0.0f, 0.0f, 0.0f, 1.35f, 0.55f, 1.25f, 0.22f, 0.24f, 0.28f);
        b.addBox(-0.22f, 0.45f, 0.12f, 0.78f, 0.48f, 0.72f, 0.28f, 0.30f, 0.35f);
        b.addBox(0.28f, 0.40f, -0.18f, 0.68f, 0.40f, 0.62f, 0.25f, 0.27f, 0.32f);
        // Cristais de Aco Sombrio (azul-violeta vibrante)
        b.addBox(0.05f, 0.75f, 0.02f, 0.30f, 0.78f, 0.30f, 0.34f, 0.42f, 0.96f);
        b.addBox(-0.34f, 0.68f, -0.14f, 0.22f, 0.54f, 0.22f, 0.48f, 0.32f, 0.94f);
        b.addBox(0.36f, 0.62f, 0.22f, 0.20f, 0.46f, 0.20f, 0.28f, 0.58f, 0.98f);
        b.addBox(-0.08f, 0.50f, 0.40f, 0.18f, 0.36f, 0.18f, 0.42f, 0.36f, 0.92f);
        return b.build();
    }

    /**
     * Bau do World Boss (RESOURCE_NODE dinamico): madeira nobre, faixas douradas e gema luminosa no topo.
     */
    public static MeshData createBossChestMesh() {
        Builder b = new Builder(8 * 36);
        // Corpo principal de madeira nobre
        b.addBox(0.0f, 0.0f, 0.0f, 1.16f, 0.62f, 0.78f, 0.46f, 0.25f, 0.12f);
        // Tampa levemente elevada
        b.addBox(0.0f, 0.62f, 0.0f, 1.22f, 0.24f, 0.84f, 0.54f, 0.30f, 0.14f);
        // Faixas de ouro nas laterais
        b.addBox(-0.44f, 0.0f, 0.0f, 0.12f, 0.88f, 0.86f, 0.96f, 0.78f, 0.18f);
        b.addBox(0.44f, 0.0f, 0.0f, 0.12f, 0.88f, 0.86f, 0.96f, 0.78f, 0.18f);
        // Aro dourado da borda central
        b.addBox(0.0f, 0.56f, 0.0f, 1.24f, 0.08f, 0.86f, 0.98f, 0.82f, 0.22f);
        // Fechadura dourada frontal (+Z)
        b.addBox(0.0f, 0.44f, 0.43f, 0.22f, 0.28f, 0.08f, 1.00f, 0.86f, 0.24f);
        // Gema mitica brilhante flutuando levemente sobre a tampa
        b.addBox(0.0f, 0.92f, 0.0f, 0.26f, 0.26f, 0.26f, 0.98f, 0.36f, 0.94f);
        b.addBox(0.0f, 0.86f, 0.0f, 0.38f, 0.06f, 0.38f, 1.00f, 0.88f, 0.30f);
        return b.build();
    }

    /**
     * Arvore estilizada de fantasia em camadas (tronco + 3 niveis de copa verde-esmeralda).
     */
    public static MeshData createTreeMesh() {
        Builder b = new Builder(5 * 36);
        // Tronco
        b.addBox(0.0f, 0.0f, 0.0f, 0.52f, 1.60f, 0.52f, 0.44f, 0.28f, 0.16f);
        // Copa em 3 camadas
        b.addBox(0.0f, 1.45f, 0.0f, 2.30f, 0.95f, 2.30f, 0.18f, 0.50f, 0.24f);
        b.addBox(0.0f, 2.35f, 0.0f, 1.75f, 0.90f, 1.75f, 0.22f, 0.60f, 0.28f);
        b.addBox(0.0f, 3.20f, 0.0f, 1.10f, 0.85f, 1.10f, 0.28f, 0.70f, 0.32f);
        b.addBox(0.0f, 4.00f, 0.0f, 0.48f, 0.45f, 0.48f, 0.36f, 0.78f, 0.36f);
        return b.build();
    }

    /**
     * Forja de pedra com brasas incandescentes + bigorna de aco para a praca do Ferreiro.
     */
    public static MeshData createForgeAnvilMesh() {
        Builder b = new Builder(7 * 36);
        // Fornalha de pedra
        b.addBox(-0.65f, 0.0f, 0.0f, 1.40f, 1.10f, 1.20f, 0.42f, 0.44f, 0.48f);
        // Chamine
        b.addBox(-0.65f, 1.10f, -0.20f, 0.75f, 1.35f, 0.70f, 0.36f, 0.38f, 0.42f);
        // Brasas acesas
        b.addBox(-0.65f, 0.78f, 0.30f, 0.85f, 0.34f, 0.58f, 0.98f, 0.44f, 0.12f);
        b.addBox(-0.65f, 0.98f, 0.30f, 0.54f, 0.20f, 0.36f, 1.00f, 0.80f, 0.22f);
        // Base da bigorna
        b.addBox(0.95f, 0.0f, 0.15f, 0.65f, 0.45f, 0.55f, 0.40f, 0.26f, 0.14f);
        // Corpo e topo da bigorna de ferro
        b.addBox(0.95f, 0.45f, 0.15f, 0.45f, 0.28f, 0.36f, 0.28f, 0.30f, 0.35f);
        b.addBox(0.95f, 0.73f, 0.15f, 0.96f, 0.24f, 0.44f, 0.38f, 0.42f, 0.48f);
        return b.build();
    }

    /**
     * Anel magico runico 3D plano no chao (Target Lock, Aura do Heroi, Click-to-Move e Ondas de Skill estilo AVATARA).
     */
    public static MeshData createMagicRingMesh(
            float innerRadius,
            float outerRadius,
            float yOffset,
            float r,
            float g,
            float b,
            boolean withCardinalPointers
    ) {
        if (!Float.isFinite(innerRadius) || !Float.isFinite(outerRadius) || innerRadius <= 0f || outerRadius <= innerRadius) {
            throw new IllegalArgumentException("Raios invalidos para anel magico.");
        }
        int segments = 24;
        Builder builder = new Builder((segments * 6) + (withCardinalPointers ? 24 : 0));
        for (int i = 0; i < segments; i++) {
            float a0 = (float) ((Math.PI * 2.0 * i) / segments);
            float a1 = (float) ((Math.PI * 2.0 * (i + 1)) / segments);
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            builder.addQuad(
                    c0 * innerRadius, yOffset, s0 * innerRadius,
                    c0 * outerRadius, yOffset, s0 * outerRadius,
                    c1 * outerRadius, yOffset, s1 * outerRadius,
                    c1 * innerRadius, yOffset, s1 * innerRadius,
                    r, g, b,
                    0f, 1f, 0f
            );
        }

        if (withCardinalPointers) {
            float pr0 = outerRadius + 0.04f;
            float pr1 = outerRadius + 0.24f;
            float halfAng = 0.14f;
            for (int k = 0; k < 4; k++) {
                float baseAng = (float) (k * Math.PI * 0.5);
                float tipX = (float) Math.cos(baseAng) * innerRadius * 0.84f;
                float tipZ = (float) Math.sin(baseAng) * innerRadius * 0.84f;
                float lX = (float) Math.cos(baseAng - halfAng) * pr1;
                float lZ = (float) Math.sin(baseAng - halfAng) * pr1;
                float rX = (float) Math.cos(baseAng + halfAng) * pr1;
                float rZ = (float) Math.sin(baseAng + halfAng) * pr1;
                builder.addTriangle(
                        tipX, yOffset + 0.005f, tipZ,
                        lX, yOffset + 0.005f, lZ,
                        rX, yOffset + 0.005f, rZ,
                        Math.min(1f, r * 1.15f), Math.min(1f, g * 1.15f), Math.min(1f, b * 1.15f),
                        0f, 1f, 0f
                );
                float outTipX = (float) Math.cos(baseAng) * (pr1 + 0.12f);
                float outTipZ = (float) Math.sin(baseAng) * (pr1 + 0.12f);
                builder.addTriangle(
                        (float) Math.cos(baseAng - 0.09f) * pr0, yOffset + 0.005f, (float) Math.sin(baseAng - 0.09f) * pr0,
                        outTipX, yOffset + 0.005f, outTipZ,
                        (float) Math.cos(baseAng + 0.09f) * pr0, yOffset + 0.005f, (float) Math.sin(baseAng + 0.09f) * pr0,
                        r, g, b,
                        0f, 1f, 0f
                );
            }
        }
        return builder.build();
    }

    private static final class Builder {
        private float[] pos;
        private float[] col;
        private float[] norm;
        private int cursor = 0;

        Builder(int estimatedVertices) {
            int cap = Math.max(18, estimatedVertices * 3);
            this.pos = new float[cap];
            this.col = new float[cap];
            this.norm = new float[cap];
        }

        void addBox(
                float centerX, float bottomY, float centerZ,
                float width, float height, float depth,
                float r, float g, float b
        ) {
            float x0 = centerX - (width * 0.5f);
            float x1 = centerX + (width * 0.5f);
            float y0 = bottomY;
            float y1 = bottomY + height;
            float z0 = centerZ - (depth * 0.5f);
            float z1 = centerZ + (depth * 0.5f);

            // Frente (+Z)
            addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, 0f, 0f, 1f);
            // Tras (-Z)
            addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, 0f, 0f, -1f);
            // Direita (+X)
            addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, 1f, 0f, 0f);
            // Esquerda (-X)
            addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, -1f, 0f, 0f);
            // Topo (+Y)
            addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, 0f, 1f, 0f);
            // Base (-Y)
            addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.7f, g * 0.7f, b * 0.7f, 0f, -1f, 0f);
        }

        void addQuad(
                float ax, float ay, float az,
                float bx, float by, float bz,
                float cx, float cy, float cz,
                float dx, float dy, float dz,
                float r, float g, float b,
                float nx, float ny, float nz
        ) {
            addTriangle(ax, ay, az, bx, by, bz, cx, cy, cz, r, g, b, nx, ny, nz);
            addTriangle(ax, ay, az, cx, cy, cz, dx, dy, dz, r, g, b, nx, ny, nz);
        }

        void addTriangle(
                float ax, float ay, float az,
                float bx, float by, float bz,
                float cx, float cy, float cz,
                float r, float g, float b,
                float nx, float ny, float nz
        ) {
            ensureCapacity(9);
            put(ax, ay, az, r, g, b, nx, ny, nz);
            put(bx, by, bz, r, g, b, nx, ny, nz);
            put(cx, cy, cz, r, g, b, nx, ny, nz);
        }

        private void put(float x, float y, float z, float r, float g, float b, float nx, float ny, float nz) {
            pos[cursor] = x;
            pos[cursor + 1] = y;
            pos[cursor + 2] = z;
            col[cursor] = r;
            col[cursor + 1] = g;
            col[cursor + 2] = b;
            norm[cursor] = nx;
            norm[cursor + 1] = ny;
            norm[cursor + 2] = nz;
            cursor += 3;
        }

        private void ensureCapacity(int additionalFloats) {
            if (cursor + additionalFloats <= pos.length) {
                return;
            }
            int newSize = Math.max(pos.length * 2, cursor + additionalFloats);
            pos = Arrays.copyOf(pos, newSize);
            col = Arrays.copyOf(col, newSize);
            norm = Arrays.copyOf(norm, newSize);
        }

        MeshData build() {
            return new MeshData(
                    Arrays.copyOf(pos, cursor),
                    Arrays.copyOf(col, cursor),
                    Arrays.copyOf(norm, cursor),
                    MeshData.PrimitiveType.TRIANGLES
            );
        }
    }
}
