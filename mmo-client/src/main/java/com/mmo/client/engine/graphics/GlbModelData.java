package com.mmo.client.engine.graphics;

/**
 * Dados de malha 3D carregados de um arquivo glTF 2.0 binario (.glb).
 * 100% headless (sem dependencias OpenGL/GLFW), permitindo validacao direta via JUnit 5.
 */
public record GlbModelData(
        float[] positions,
        float[] normals,
        float[] texCoords,
        int[] indices,
        byte[] baseColorImageBytes,
        float[] baseColorFactor
) {
    public GlbModelData {
        if (positions == null || positions.length == 0 || positions.length % 3 != 0) {
            throw new IllegalArgumentException("positions deve ser multiplo de 3 e nao vazio.");
        }
        int vertexCount = positions.length / 3;
        if (normals == null || normals.length != positions.length) {
            throw new IllegalArgumentException("normals deve ter o mesmo tamanho de positions.");
        }
        if (texCoords == null || texCoords.length != vertexCount * 2) {
            throw new IllegalArgumentException("texCoords deve ter 2 floats por vertice.");
        }
        if (indices == null || indices.length == 0 || indices.length % 3 != 0) {
            throw new IllegalArgumentException("indices deve ser multiplo de 3 e nao vazio.");
        }
        if (baseColorFactor == null || baseColorFactor.length != 4) {
            baseColorFactor = new float[]{1.0f, 1.0f, 1.0f, 1.0f};
        }
    }

    public int vertexCount() {
        return positions.length / 3;
    }

    public int triangleCount() {
        return indices.length / 3;
    }
}
