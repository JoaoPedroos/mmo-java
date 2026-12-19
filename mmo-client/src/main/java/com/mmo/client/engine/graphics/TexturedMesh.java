package com.mmo.client.engine.graphics;

import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL33.*;

/**
 * Malha 3D indexada com textura 2D (albedo) carregada de um arquivo GLB 2.0.
 * Zero alocacoes no loop de renderizacao e liberacao explicita de GPU/off-heap em {@link #close()}.
 */
public final class TexturedMesh implements AutoCloseable {

    private final int vaoId;
    private final int posVboId;
    private final int normVboId;
    private final int uvVboId;
    private final int eboId;
    private final int textureId;
    private final int indexCount;
    private final float[] baseColorFactor;

    public TexturedMesh(GlbModelData data) {
        this.indexCount = data.indices().length;
        this.baseColorFactor = data.baseColorFactor().clone();

        this.vaoId = glGenVertexArrays();
        glBindVertexArray(vaoId);

        this.posVboId = uploadFloatAttribute(0, 3, data.positions());
        this.normVboId = uploadFloatAttribute(1, 3, data.normals());
        this.uvVboId = uploadFloatAttribute(2, 2, data.texCoords());

        this.eboId = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, eboId);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, data.indices(), GL_STATIC_DRAW);

        glBindVertexArray(0);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, 0);

        this.textureId = uploadTexture(data.baseColorImageBytes(), this.baseColorFactor);
    }

    public float[] baseColorFactor() {
        return baseColorFactor;
    }

    public void render() {
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, textureId);
        glBindVertexArray(vaoId);
        glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0L);
        glBindVertexArray(0);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    @Override
    public void close() {
        glDeleteTextures(textureId);
        glDeleteBuffers(eboId);
        glDeleteBuffers(posVboId);
        glDeleteBuffers(normVboId);
        glDeleteBuffers(uvVboId);
        glDeleteVertexArrays(vaoId);
    }

    private static int uploadFloatAttribute(int location, int components, float[] values) {
        int vboId = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vboId);
        glBufferData(GL_ARRAY_BUFFER, values, GL_STATIC_DRAW);
        glVertexAttribPointer(location, components, GL_FLOAT, false, 0, 0L);
        glEnableVertexAttribArray(location);
        return vboId;
    }

    private static int uploadTexture(byte[] encodedBytes, float[] fallbackRgba) {
        int texId = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texId);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);

        boolean uploaded = false;
        if (encodedBytes != null && encodedBytes.length > 0) {
            ByteBuffer encodedBuf = MemoryUtil.memAlloc(encodedBytes.length);
            ByteBuffer pixels = null;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                encodedBuf.put(encodedBytes).flip();
                IntBuffer width = stack.mallocInt(1);
                IntBuffer height = stack.mallocInt(1);
                IntBuffer channels = stack.mallocInt(1);

                // glTF 2.0 usa UV (0,0) no canto superior esquerdo (alinhado ao padrao do STBImage)
                STBImage.stbi_set_flip_vertically_on_load(false);
                pixels = STBImage.stbi_load_from_memory(encodedBuf, width, height, channels, 4);
                if (pixels != null) {
                    glTexImage2D(
                            GL_TEXTURE_2D,
                            0,
                            GL_RGBA8,
                            width.get(0),
                            height.get(0),
                            0,
                            GL_RGBA,
                            GL_UNSIGNED_BYTE,
                            pixels
                    );
                    glGenerateMipmap(GL_TEXTURE_2D);
                    uploaded = true;
                }
            } finally {
                if (pixels != null) {
                    STBImage.stbi_image_free(pixels);
                }
                MemoryUtil.memFree(encodedBuf);
            }
        }

        if (!uploaded) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer pixel = stack.malloc(4);
                pixel.put((byte) Math.round(clamp01(fallbackRgba[0]) * 255f));
                pixel.put((byte) Math.round(clamp01(fallbackRgba[1]) * 255f));
                pixel.put((byte) Math.round(clamp01(fallbackRgba[2]) * 255f));
                pixel.put((byte) Math.round(clamp01(fallbackRgba[3]) * 255f));
                pixel.flip();
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
                glGenerateMipmap(GL_TEXTURE_2D);
            }
        }

        glBindTexture(GL_TEXTURE_2D, 0);
        return texId;
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }
}
