package com.mmo.client.engine.graphics;

/**
 * Dados de geometria independentes do OpenGL (permite validacao em testes unitarios).
 */
public final class MeshData {

    public enum PrimitiveType {
        TRIANGLES,
        LINES
    }

    private final float[] positions;
    private final float[] colors;
    private final PrimitiveType primitiveType;

    public MeshData(float[] positions, float[] colors, PrimitiveType primitiveType) {
        if (positions == null || colors == null || primitiveType == null) {
            throw new IllegalArgumentException("Arrays de geometria e tipo primitivo sao obrigatorios.");
        }
        if (positions.length == 0 || positions.length % 3 != 0) {
            throw new IllegalArgumentException("Positions deve ter multiplo positivo de 3 floats.");
        }
        if (positions.length != colors.length) {
            throw new IllegalArgumentException("Positions e colors devem ter o mesmo tamanho.");
        }
        this.positions = positions;
        this.colors = colors;
        this.primitiveType = primitiveType;
    }

    public float[] positions() {
        return positions;
    }

    public float[] colors() {
        return colors;
    }

    public PrimitiveType primitiveType() {
        return primitiveType;
    }

    public int vertexCount() {
        return positions.length / 3;
    }

    /**
     * Cria um grid plano em Y = 0 com destaque nos eixos centrais X e Z.
     */
    public static MeshData createGrid(int halfExtent, float step) {
        if (halfExtent <= 0 || !Float.isFinite(step) || step <= 0f) {
            throw new IllegalArgumentException("Parametros de grid invalidos.");
        }

        int linesPerAxis = (halfExtent * 2) + 1;
        int totalVertices = linesPerAxis * 2 * 2;
        float[] pos = new float[totalVertices * 3];
        float[] col = new float[totalVertices * 3];
        float maxCoord = halfExtent * step;

        int idx = 0;
        for (int i = -halfExtent; i <= halfExtent; i++) {
            float coord = i * step;
            boolean isCenter = (i == 0);

            // Linha paralela ao eixo Z
            float rZ = isCenter ? 0.25f : 0.28f;
            float gZ = isCenter ? 0.55f : 0.31f;
            float bZ = isCenter ? 0.90f : 0.35f;
            idx = putVertex(pos, col, idx, coord, 0f, -maxCoord, rZ, gZ, bZ);
            idx = putVertex(pos, col, idx, coord, 0f, maxCoord, rZ, gZ, bZ);

            // Linha paralela ao eixo X
            float rX = isCenter ? 0.85f : 0.28f;
            float gX = isCenter ? 0.30f : 0.31f;
            float bX = isCenter ? 0.30f : 0.35f;
            idx = putVertex(pos, col, idx, -maxCoord, 0f, coord, rX, gX, bX);
            idx = putVertex(pos, col, idx, maxCoord, 0f, coord, rX, gX, bX);
        }

        return new MeshData(pos, col, PrimitiveType.LINES);
    }

    /**
     * Cria uma caixa 3D apoiada em Y = 0 com sombreamento basico por face para dar volume.
     */
    public static MeshData createColoredBox(
            float width, float height, float depth,
            float r, float g, float b
    ) {
        if (width <= 0f || height <= 0f || depth <= 0f) {
            throw new IllegalArgumentException("Dimensoes da caixa devem ser positivas.");
        }

        float x0 = -width * 0.5f;
        float x1 = width * 0.5f;
        float y0 = 0.0f;
        float y1 = height;
        float z0 = -depth * 0.5f;
        float z1 = depth * 0.5f;

        float[] pos = new float[36 * 3];
        float[] col = new float[36 * 3];
        int idx = 0;

        // Frente (+Z)
        idx = putQuad(pos, col, idx,
                x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1,
                r * 0.88f, g * 0.88f, b * 0.88f);
        // Tras (-Z)
        idx = putQuad(pos, col, idx,
                x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0,
                r * 0.80f, g * 0.80f, b * 0.80f);
        // Direita (+X)
        idx = putQuad(pos, col, idx,
                x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1,
                r * 0.70f, g * 0.70f, b * 0.70f);
        // Esquerda (-X)
        idx = putQuad(pos, col, idx,
                x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0,
                r * 0.70f, g * 0.70f, b * 0.70f);
        // Topo (+Y)
        idx = putQuad(pos, col, idx,
                x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0,
                r, g, b);
        // Base (-Y)
        putQuad(pos, col, idx,
                x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1,
                r * 0.50f, g * 0.50f, b * 0.50f);

        return new MeshData(pos, col, PrimitiveType.TRIANGLES);
    }

    private static int putQuad(
            float[] pos, float[] col, int idx,
            float ax, float ay, float az,
            float bx, float by, float bz,
            float cx, float cy, float cz,
            float dx, float dy, float dz,
            float r, float g, float b
    ) {
        idx = putVertex(pos, col, idx, ax, ay, az, r, g, b);
        idx = putVertex(pos, col, idx, bx, by, bz, r, g, b);
        idx = putVertex(pos, col, idx, cx, cy, cz, r, g, b);

        idx = putVertex(pos, col, idx, ax, ay, az, r, g, b);
        idx = putVertex(pos, col, idx, cx, cy, cz, r, g, b);
        idx = putVertex(pos, col, idx, dx, dy, dz, r, g, b);
        return idx;
    }

    private static int putVertex(
            float[] pos, float[] col, int idx,
            float x, float y, float z,
            float r, float g, float b
    ) {
        pos[idx] = x;
        pos[idx + 1] = y;
        pos[idx + 2] = z;
        col[idx] = r;
        col[idx + 1] = g;
        col[idx + 2] = b;
        return idx + 3;
    }
}