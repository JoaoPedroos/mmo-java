package com.mmo.client.engine;

import com.mmo.client.engine.graphics.GlbModelData;
import com.mmo.client.engine.graphics.GlbModelLoader;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes headless (sem OpenGL/GLFW) para o carregador glTF 2.0 (.glb) e o asset otimizado do Goblin.
 */
class GlbModelLoaderTest {

    @Test
    void shouldLoadOptimizedGoblinGlbWithValidGeometryNormalsAndEmbeddedTexture() throws IOException {
        GlbModelData model = GlbModelLoader.loadFromResource("/assets/mobs/goblin_scout.glb");

        assertNotNull(model);
        assertTrue(model.vertexCount() > 10_000, "Goblin GLB deve ter geometria detalhada");
        assertTrue(model.triangleCount() > 10_000, "Goblin GLB deve ter triangulos suficientes");
        assertTrue(model.triangleCount() <= 50_000, "Goblin GLB deve estar otimizado para tempo real");

        float[] pos = model.positions();
        float[] norm = model.normals();
        float[] uv = model.texCoords();

        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;

        for (int i = 0; i < model.vertexCount(); i++) {
            float x = pos[i * 3];
            float y = pos[i * 3 + 1];
            float z = pos[i * 3 + 2];
            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;

            float nx = norm[i * 3];
            float ny = norm[i * 3 + 1];
            float nz = norm[i * 3 + 2];
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            assertEquals(1.0f, len, 0.01f, "Normais devem ser unitarias");

            assertTrue(Float.isFinite(uv[i * 2]) && Float.isFinite(uv[i * 2 + 1]));
        }

        assertEquals(0.0f, minY, 0.02f, "Pes do Goblin devem encostar no chao Y=0");
        assertEquals(1.38f, maxY, 0.05f, "Altura do Goblin deve estar normalizada para a escala do mundo");

        byte[] img = model.baseColorImageBytes();
        assertNotNull(img, "Textura albedo embutida deve existir no GLB");
        assertTrue(img.length > 10_000, "Textura albedo deve estar preenchida");
        // Assinatura JPEG (FF D8)
        assertEquals((byte) 0xFF, img[0]);
        assertEquals((byte) 0xD8, img[1]);

        // Verifica decodificacao real da textura via lwjgl-stb (headless, sem OpenGL)
        var encoded = org.lwjgl.system.MemoryUtil.memAlloc(img.length);
        java.nio.ByteBuffer pixels = null;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            encoded.put(img).flip();
            var w = stack.mallocInt(1);
            var h = stack.mallocInt(1);
            var ch = stack.mallocInt(1);
            pixels = org.lwjgl.stb.STBImage.stbi_load_from_memory(encoded, w, h, ch, 4);
            assertNotNull(pixels, "STBImage deve decodificar a textura albedo embutida");
            assertEquals(1024, w.get(0));
            assertEquals(1024, h.get(0));
            assertEquals(1024 * 1024 * 4, pixels.remaining());
        } finally {
            if (pixels != null) {
                org.lwjgl.stb.STBImage.stbi_image_free(pixels);
            }
            org.lwjgl.system.MemoryUtil.memFree(encoded);
        }
    }

    @Test
    void shouldLoadMedievalMapGlbSceneWithAllMaterialsAndDecodableTextures() throws IOException {
        var parts = GlbModelLoader.loadSceneFromResource("/assets/maps/medieval_map.glb");

        assertNotNull(parts);
        assertTrue(parts.size() >= 3, "Mapa medieval esculpido deve conter os atlas de terreno, vila e ruinas (encontrado: " + parts.size() + ")");

        int totalTris = 0;
        float minX = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;

        for (GlbModelData part : parts) {
            assertTrue(part.vertexCount() > 0);
            assertTrue(part.triangleCount() > 0);
            totalTris += part.triangleCount();

            float[] pos = part.positions();
            float[] norm = part.normals();
            float[] uv = part.texCoords();
            for (int i = 0; i < part.vertexCount(); i++) {
                float x = pos[i * 3];
                float y = pos[i * 3 + 1];
                float z = pos[i * 3 + 2];
                assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (z < minZ) minZ = z;
                if (z > maxZ) maxZ = z;

                float nx = norm[i * 3];
                float ny = norm[i * 3 + 1];
                float nz = norm[i * 3 + 2];
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                assertEquals(1.0f, len, 0.02f, "Normais do mapa medieval devem ser unitarias");
                assertTrue(Float.isFinite(uv[i * 2]) && Float.isFinite(uv[i * 2 + 1]));
            }

            byte[] img = part.baseColorImageBytes();
            assertNotNull(img, "Cada atlas do mapa medieval deve conter textura embutida");
            assertTrue(img.length > 1_000);

            var encoded = org.lwjgl.system.MemoryUtil.memAlloc(img.length);
            java.nio.ByteBuffer pixels = null;
            try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
                encoded.put(img).flip();
                var w = stack.mallocInt(1);
                var h = stack.mallocInt(1);
                var ch = stack.mallocInt(1);
                pixels = org.lwjgl.stb.STBImage.stbi_load_from_memory(encoded, w, h, ch, 4);
                assertNotNull(pixels, "STBImage deve decodificar todos os atlas do mapa medieval");
                assertTrue(w.get(0) >= 512 && h.get(0) >= 512);
            } finally {
                if (pixels != null) {
                    org.lwjgl.stb.STBImage.stbi_image_free(pixels);
                }
                org.lwjgl.system.MemoryUtil.memFree(encoded);
            }
        }

        assertTrue(totalTris >= 25_000 && totalTris <= 220_000, "Triangulos do mapa esculpido devem estar em faixa saudavel: " + totalTris);
        assertTrue(minX <= -40.0f && maxX >= 40.0f, "Mapa deve cobrir toda a extensao X do mundo");
        assertTrue(minZ <= -40.0f && maxZ >= 40.0f, "Mapa deve cobrir toda a extensao Z do mundo");
    }

    @Test
    void shouldLoadAllSculptedAvataraCharacterAndChestGlbsGroundedWithTextures() throws IOException {
        String[] heroAssets = {
                "/assets/characters/hero_adventurer.glb",
                "/assets/characters/hero_knight.glb",
                "/assets/characters/hero_arcanist.glb",
                "/assets/characters/hero_blacksmith.glb",
                "/assets/characters/hero_legendary.glb"
        };

        for (String path : heroAssets) {
            GlbModelData hero = GlbModelLoader.loadFromResource(path);
            assertTrue(hero.triangleCount() >= 2_500 && hero.triangleCount() <= 15_000,
                    "Avatar " + path + " deve ter malha esculpida otimizada");
            assertGroundedAndDecodable(hero, 1.70f, 1.92f, path);
        }

        GlbModelData chest = GlbModelLoader.loadFromResource("/assets/props/boss_chest_gold.glb");
        assertTrue(chest.triangleCount() >= 500 && chest.triangleCount() <= 5_000);
        assertGroundedAndDecodable(chest, 0.88f, 1.05f, "/assets/props/boss_chest_gold.glb");
    }

    private static void assertGroundedAndDecodable(GlbModelData model, float minExpectedH, float maxExpectedH, String label) {
        float[] pos = model.positions();
        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < model.vertexCount(); i++) {
            float y = pos[i * 3 + 1];
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }
        assertEquals(0.0f, minY, 0.02f, label + " deve estar apoiado em Y=0");
        assertTrue(maxY >= minExpectedH && maxY <= maxExpectedH, label + " altura inesperada: " + maxY);

        byte[] img = model.baseColorImageBytes();
        assertNotNull(img, label + " deve possuir textura embutida");
        var encoded = org.lwjgl.system.MemoryUtil.memAlloc(img.length);
        java.nio.ByteBuffer pixels = null;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            encoded.put(img).flip();
            var w = stack.mallocInt(1);
            var h = stack.mallocInt(1);
            var ch = stack.mallocInt(1);
            pixels = org.lwjgl.stb.STBImage.stbi_load_from_memory(encoded, w, h, ch, 4);
            assertNotNull(pixels, "STBImage deve decodificar textura de " + label);
            assertEquals(512, w.get(0));
            assertEquals(512, h.get(0));
        } finally {
            if (pixels != null) {
                org.lwjgl.stb.STBImage.stbi_image_free(pixels);
            }
            org.lwjgl.system.MemoryUtil.memFree(encoded);
        }
    }

    @Test
    void shouldRejectTruncatedOrInvalidMagicGlbBytes() throws IOException {
        var sceneParts = GlbModelLoader.loadSceneFromResource("/assets/mobs/goblin_scout.glb");
        assertEquals(1, sceneParts.size(), "Cena do Goblin deve conter 1 malha otimizada");
        assertThrows(IOException.class, () -> GlbModelLoader.loadFromBytes(new byte[4]));
        assertThrows(IOException.class, () -> GlbModelLoader.loadFromBytes("NOT_A_GLB_FILE_1234567890".getBytes()));
        assertThrows(IOException.class, () -> GlbModelLoader.loadFromResource("/assets/mobs/nao_existe.glb"));
    }
}
