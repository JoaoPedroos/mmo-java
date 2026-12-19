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
    private final float[] normals;
    private final PrimitiveType primitiveType;

    public MeshData(float[] positions, float[] colors, PrimitiveType primitiveType) {
        this(positions, colors, defaultUpNormals(positions), primitiveType);
    }

    public MeshData(float[] positions, float[] colors, float[] normals, PrimitiveType primitiveType) {
        if (positions == null || colors == null || normals == null || primitiveType == null) {
            throw new IllegalArgumentException("Arrays de geometria, normais e tipo primitivo sao obrigatorios.");
        }
        if (positions.length == 0 || positions.length % 3 != 0) {
            throw new IllegalArgumentException("Positions deve ter multiplo positivo de 3 floats.");
        }
        if (positions.length != colors.length || positions.length != normals.length) {
            throw new IllegalArgumentException("Positions, colors e normals devem ter o mesmo tamanho.");
        }
        this.positions = positions;
        this.colors = colors;
        this.normals = normals;
        this.primitiveType = primitiveType;
    }

    private static float[] defaultUpNormals(float[] positions) {
        if (positions == null) {
            return null;
        }
        float[] up = new float[positions.length];
        for (int i = 0; i + 2 < up.length; i += 3) {
            up[i] = 0f;
            up[i + 1] = 1f;
            up[i + 2] = 0f;
        }
        return up;
    }

    public float[] positions() {
        return positions;
    }

    public float[] colors() {
        return colors;
    }

    public float[] normals() {
        return normals;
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
            idx = putVertex(pos, col, null, idx, coord, 0f, -maxCoord, rZ, gZ, bZ, 0f, 1f, 0f);
            idx = putVertex(pos, col, null, idx, coord, 0f, maxCoord, rZ, gZ, bZ, 0f, 1f, 0f);

            // Linha paralela ao eixo X
            float rX = isCenter ? 0.85f : 0.28f;
            float gX = isCenter ? 0.30f : 0.31f;
            float bX = isCenter ? 0.30f : 0.35f;
            idx = putVertex(pos, col, null, idx, -maxCoord, 0f, coord, rX, gX, bX, 0f, 1f, 0f);
            idx = putVertex(pos, col, null, idx, maxCoord, 0f, coord, rX, gX, bX, 0f, 1f, 0f);
        }

        return new MeshData(pos, col, PrimitiveType.LINES);
    }

    /**
     * Cria uma caixa 3D apoiada em Y = 0 com normais unitarias por face.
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
        float[] norm = new float[36 * 3];
        int idx = 0;

        // Frente (+Z)
        idx = putQuad(pos, col, norm, idx,
                x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1,
                r * 0.92f, g * 0.92f, b * 0.92f, 0f, 0f, 1f);
        // Tras (-Z)
        idx = putQuad(pos, col, norm, idx,
                x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0,
                r * 0.85f, g * 0.85f, b * 0.85f, 0f, 0f, -1f);
        // Direita (+X)
        idx = putQuad(pos, col, norm, idx,
                x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1,
                r * 0.82f, g * 0.82f, b * 0.82f, 1f, 0f, 0f);
        // Esquerda (-X)
        idx = putQuad(pos, col, norm, idx,
                x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0,
                r * 0.82f, g * 0.82f, b * 0.82f, -1f, 0f, 0f);
        // Topo (+Y)
        idx = putQuad(pos, col, norm, idx,
                x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0,
                r, g, b, 0f, 1f, 0f);
        // Base (-Y)
        putQuad(pos, col, norm, idx,
                x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1,
                r * 0.60f, g * 0.60f, b * 0.60f, 0f, -1f, 0f);

        return new MeshData(pos, col, norm, PrimitiveType.TRIANGLES);
    }

    private static int putQuad(
            float[] pos, float[] col, float[] norm, int idx,
            float ax, float ay, float az,
            float bx, float by, float bz,
            float cx, float cy, float cz,
            float dx, float dy, float dz,
            float r, float g, float b,
            float nx, float ny, float nz
    ) {
        idx = putVertex(pos, col, norm, idx, ax, ay, az, r, g, b, nx, ny, nz);
        idx = putVertex(pos, col, norm, idx, bx, by, bz, r, g, b, nx, ny, nz);
        idx = putVertex(pos, col, norm, idx, cx, cy, cz, r, g, b, nx, ny, nz);

        idx = putVertex(pos, col, norm, idx, ax, ay, az, r, g, b, nx, ny, nz);
        idx = putVertex(pos, col, norm, idx, cx, cy, cz, r, g, b, nx, ny, nz);
        idx = putVertex(pos, col, norm, idx, dx, dy, dz, r, g, b, nx, ny, nz);
        return idx;
    }

    private static int putVertex(
            float[] pos, float[] col, float[] norm, int idx,
            float x, float y, float z,
            float r, float g, float b,
            float nx, float ny, float nz
    ) {
        pos[idx] = x;
        pos[idx + 1] = y;
        pos[idx + 2] = z;
        col[idx] = r;
        col[idx + 1] = g;
        col[idx + 2] = b;
        if (norm != null) {
            norm[idx] = nx;
            norm[idx + 1] = ny;
            norm[idx + 2] = nz;
        }
        return idx + 3;
    }
}