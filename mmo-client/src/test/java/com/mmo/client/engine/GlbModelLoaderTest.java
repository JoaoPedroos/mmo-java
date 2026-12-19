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
    void shouldRejectTruncatedOrInvalidMagicGlbBytes() throws IOException {
        var sceneParts = GlbModelLoader.loadSceneFromResource("/assets/mobs/goblin_scout.glb");
        assertEquals(1, sceneParts.size(), "Cena do Goblin deve conter 1 malha otimizada");
        assertThrows(IOException.class, () -> GlbModelLoader.loadFromBytes(new byte[4]));
        assertThrows(IOException.class, () -> GlbModelLoader.loadFromBytes("NOT_A_GLB_FILE_1234567890".getBytes()));
        assertThrows(IOException.class, () -> GlbModelLoader.loadFromResource("/assets/mobs/nao_existe.glb"));
    }
}
