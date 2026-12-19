package com.mmo.client.engine.graphics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Carregador puro em Java para arquivos glTF 2.0 binarios (.glb).
 *
 * Suporta bufferViews intercalados (byteStride) ou continuos, indices UNSIGNED_BYTE/SHORT/INT,
 * atributos POSITION/NORMAL/TEXCOORD_0 e textura PBR baseColor embutida (PNG/JPEG).
 * 100% headless e sem dependencias nativas extras alem de lwjgl-stb (para decodificar a imagem na GPU).
 */
public final class GlbModelLoader {

    private static final int GLB_MAGIC = 0x46546C67; // "glTF"
    private static final int CHUNK_JSON = 0x4E4F534A; // "JSON"
    private static final int CHUNK_BIN = 0x004E4942; // "BIN\0"

    private static final int COMP_UNSIGNED_BYTE = 5121;
    private static final int COMP_UNSIGNED_SHORT = 5123;
    private static final int COMP_UNSIGNED_INT = 5125;
    private static final int COMP_FLOAT = 5126;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private GlbModelLoader() {
    }

    public static GlbModelData loadFromResource(String resourcePath) throws IOException {
        try (InputStream in = GlbModelLoader.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("Recurso GLB nao encontrado no classpath: " + resourcePath);
            }
            return loadFromBytes(in.readAllBytes());
        }
    }

    public static GlbModelData loadFromPath(Path path) throws IOException {
        return loadFromBytes(Files.readAllBytes(path));
    }

    public static GlbModelData loadFromBytes(byte[] glbBytes) throws IOException {
        if (glbBytes == null || glbBytes.length < 20) {
            throw new IOException("Arquivo GLB truncado ou vazio.");
        }

        ByteBuffer buf = ByteBuffer.wrap(glbBytes).order(ByteOrder.LITTLE_ENDIAN);
        int magic = buf.getInt();
        int version = buf.getInt();
        int totalLength = buf.getInt();
        if (magic != GLB_MAGIC || version != 2) {
            throw new IOException("Cabecalho GLB 2.0 invalido (magic=0x" + Integer.toHexString(magic) + ", v=" + version + ").");
        }
        if (totalLength > glbBytes.length) {
            throw new IOException("Tamanho declarado no GLB excede o tamanho do arquivo.");
        }

        byte[] jsonBytes = null;
        byte[] binBytes = null;

        while (buf.position() + 8 <= totalLength) {
            int chunkLength = buf.getInt();
            int chunkType = buf.getInt();
            if (chunkLength < 0 || buf.position() + chunkLength > totalLength) {
                throw new IOException("Chunk GLB corrompido (chunkLength=" + chunkLength + ").");
            }
            byte[] chunkData = new byte[chunkLength];
            buf.get(chunkData);
            if (chunkType == CHUNK_JSON) {
                jsonBytes = chunkData;
            } else if (chunkType == CHUNK_BIN) {
                binBytes = chunkData;
            }
        }

        if (jsonBytes == null || binBytes == null) {
            throw new IOException("GLB nao contem ambos os chunks obrigatorios JSON e BIN.");
        }

        JsonNode root = MAPPER.readTree(new String(jsonBytes, StandardCharsets.UTF_8));
        JsonNode meshes = root.path("meshes");
        if (!meshes.isArray() || meshes.isEmpty()) {
            throw new IOException("GLB nao possui nenhuma malha em 'meshes'.");
        }

        JsonNode primitive = meshes.get(0).path("primitives").get(0);
        if (primitive == null || primitive.isMissingNode()) {
            throw new IOException("GLB nao possui primitiva valida na malha 0.");
        }

        JsonNode attrs = primitive.path("attributes");
        if (!attrs.has("POSITION")) {
            throw new IOException("Primitiva GLB sem atributo POSITION.");
        }

        JsonNode accessors = root.path("accessors");
        JsonNode bufferViews = root.path("bufferViews");
        ByteBuffer binBuf = ByteBuffer.wrap(binBytes).order(ByteOrder.LITTLE_ENDIAN);

        float[] positions = readFloatVecAccessor(accessors, bufferViews, binBuf, attrs.get("POSITION").asInt(), 3);
        int vertexCount = positions.length / 3;

        int[] indices;
        if (primitive.has("indices")) {
            indices = readIndicesAccessor(accessors, bufferViews, binBuf, primitive.get("indices").asInt(), vertexCount);
        } else {
            indices = new int[vertexCount];
            for (int i = 0; i < vertexCount; i++) {
                indices[i] = i;
            }
        }

        float[] normals;
        if (attrs.has("NORMAL")) {
            normals = readFloatVecAccessor(accessors, bufferViews, binBuf, attrs.get("NORMAL").asInt(), 3);
            normalizeNormals(normals);
        } else {
            normals = computeSmoothNormals(positions, indices);
        }

        float[] texCoords;
        if (attrs.has("TEXCOORD_0")) {
            texCoords = readFloatVecAccessor(accessors, bufferViews, binBuf, attrs.get("TEXCOORD_0").asInt(), 2);
        } else {
            texCoords = new float[vertexCount * 2];
        }

        byte[] baseColorImageBytes = null;
        float[] baseColorFactor = new float[]{1.0f, 1.0f, 1.0f, 1.0f};

        if (primitive.has("material")) {
            int matIdx = primitive.get("material").asInt();
            JsonNode mat = root.path("materials").get(matIdx);
            if (mat != null) {
                JsonNode pbr = mat.path("pbrMetallicRoughness");
                JsonNode factor = pbr.path("baseColorFactor");
                if (factor.isArray() && factor.size() == 4) {
                    for (int i = 0; i < 4; i++) {
                        baseColorFactor[i] = (float) factor.get(i).asDouble(1.0);
                    }
                }
                JsonNode baseTex = pbr.path("baseColorTexture");
                if (baseTex.has("index")) {
                    int texIdx = baseTex.get("index").asInt();
                    JsonNode texNode = root.path("textures").get(texIdx);
                    if (texNode != null && texNode.has("source")) {
                        int imgIdx = texNode.get("source").asInt();
                        JsonNode imgNode = root.path("images").get(imgIdx);
                        if (imgNode != null && imgNode.has("bufferView")) {
                            JsonNode bv = bufferViews.get(imgNode.get("bufferView").asInt());
                            int offset = bv.path("byteOffset").asInt(0);
                            int length = bv.path("byteLength").asInt(0);
                            if (offset >= 0 && length > 0 && offset + length <= binBytes.length) {
                                baseColorImageBytes = new byte[length];
                                System.arraycopy(binBytes, offset, baseColorImageBytes, 0, length);
                            }
                        }
                    }
                }
            }
        }

        return new GlbModelData(positions, normals, texCoords, indices, baseColorImageBytes, baseColorFactor);
    }

    private static float[] readFloatVecAccessor(
            JsonNode accessors,
            JsonNode bufferViews,
            ByteBuffer binBuf,
            int accessorIndex,
            int components
    ) throws IOException {
        JsonNode acc = accessors.get(accessorIndex);
        if (acc == null) {
            throw new IOException("Accessor inexistente: " + accessorIndex);
        }
        int compType = acc.path("componentType").asInt();
        if (compType != COMP_FLOAT) {
            throw new IOException("Esperado componentType FLOAT (5126), encontrado: " + compType);
        }
        int count = acc.path("count").asInt();
        int accOffset = acc.path("byteOffset").asInt(0);
        JsonNode bv = bufferViews.get(acc.path("bufferView").asInt());
        int bvOffset = bv.path("byteOffset").asInt(0);
        int defaultStride = components * Float.BYTES;
        int stride = bv.path("byteStride").asInt(0);
        if (stride <= 0) {
            stride = defaultStride;
        }

        float[] out = new float[count * components];
        int base = bvOffset + accOffset;
        for (int i = 0; i < count; i++) {
            int pos = base + (i * stride);
            for (int c = 0; c < components; c++) {
                float val = binBuf.getFloat(pos + (c * Float.BYTES));
                out[(i * components) + c] = Float.isFinite(val) ? val : 0.0f;
            }
        }
        return out;
    }

    private static int[] readIndicesAccessor(
            JsonNode accessors,
            JsonNode bufferViews,
            ByteBuffer binBuf,
            int accessorIndex,
            int vertexCount
    ) throws IOException {
        JsonNode acc = accessors.get(accessorIndex);
        int compType = acc.path("componentType").asInt();
        int count = acc.path("count").asInt();
        int accOffset = acc.path("byteOffset").asInt(0);
        JsonNode bv = bufferViews.get(acc.path("bufferView").asInt());
        int bvOffset = bv.path("byteOffset").asInt(0);
        int elemSize = switch (compType) {
            case COMP_UNSIGNED_BYTE -> 1;
            case COMP_UNSIGNED_SHORT -> 2;
            case COMP_UNSIGNED_INT -> 4;
            default -> throw new IOException("Tipo de indice GLB nao suportado: " + compType);
        };
        int stride = bv.path("byteStride").asInt(0);
        if (stride <= 0) {
            stride = elemSize;
        }

        int[] out = new int[count];
        int base = bvOffset + accOffset;
        for (int i = 0; i < count; i++) {
            int pos = base + (i * stride);
            int idx = switch (compType) {
                case COMP_UNSIGNED_BYTE -> binBuf.get(pos) & 0xFF;
                case COMP_UNSIGNED_SHORT -> binBuf.getShort(pos) & 0xFFFF;
                case COMP_UNSIGNED_INT -> binBuf.getInt(pos);
                default -> 0;
            };
            if (idx < 0 || idx >= vertexCount) {
                throw new IOException("Indice fora dos limites de vertices: " + idx + " / " + vertexCount);
            }
            out[i] = idx;
        }
        return out;
    }

    private static void normalizeNormals(float[] normals) {
        for (int i = 0; i < normals.length; i += 3) {
            float nx = normals[i];
            float ny = normals[i + 1];
            float nz = normals[i + 2];
            float len = (float) Math.sqrt((nx * nx) + (ny * ny) + (nz * nz));
            if (len > 1e-6f) {
                normals[i] = nx / len;
                normals[i + 1] = ny / len;
                normals[i + 2] = nz / len;
            } else {
                normals[i] = 0.0f;
                normals[i + 1] = 1.0f;
                normals[i + 2] = 0.0f;
            }
        }
    }

    private static float[] computeSmoothNormals(float[] positions, int[] indices) {
        float[] normals = new float[positions.length];
        for (int i = 0; i + 2 < indices.length; i += 3) {
            int i0 = indices[i] * 3;
            int i1 = indices[i + 1] * 3;
            int i2 = indices[i + 2] * 3;
            float ax = positions[i1] - positions[i0];
            float ay = positions[i1 + 1] - positions[i0 + 1];
            float az = positions[i1 + 2] - positions[i0 + 2];
            float bx = positions[i2] - positions[i0];
            float by = positions[i2 + 1] - positions[i0 + 1];
            float bz = positions[i2 + 2] - positions[i0 + 2];
            float nx = (ay * bz) - (az * by);
            float ny = (az * bx) - (ax * bz);
            float nz = (ax * by) - (ay * bx);
            normals[i0] += nx;
            normals[i0 + 1] += ny;
            normals[i0 + 2] += nz;
            normals[i1] += nx;
            normals[i1 + 1] += ny;
            normals[i1 + 2] += nz;
            normals[i2] += nx;
            normals[i2 + 1] += ny;
            normals[i2 + 2] += nz;
        }
        normalizeNormals(normals);
        return normals;
    }
}
