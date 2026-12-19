package com.mmo.server.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Persistencia JSON assincrona e atomica por personagem em disco (data/saves/players/).
 *
 * Isolada em thread daemon dedicada para nunca bloquear o loop de 20 ticks/s do GameWorld.
 * Sanitiza nomes contra path traversal (../) antes de resolver qualquer arquivo.
 */
public final class JsonPlayerRepository implements PlayerRepository {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    private final Path playersDir;
    private final ExecutorService ioExecutor;

    public JsonPlayerRepository(Path playersDir) throws IOException {
        this.playersDir = playersDir.toAbsolutePath().normalize();
        Files.createDirectories(this.playersDir);
        this.ioExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "mmo-server-persistence");
            t.setDaemon(true);
            return t;
        });
    }

    public static JsonPlayerRepository createDefault() throws IOException {
        Path directData = Path.of("data").toAbsolutePath().normalize();
        Path parentData = Path.of("..", "data").toAbsolutePath().normalize();
        Path baseData = Files.isDirectory(directData)
                ? directData
                : (Files.isDirectory(parentData) ? parentData : directData);
        return new JsonPlayerRepository(baseData.resolve("saves").resolve("players"));
    }

    @Override
    public Optional<PlayerSaveData> loadByName(String playerName) {
        Path file = resolvePlayerFile(playerName);
        if (file == null || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            PlayerSaveData data = MAPPER.readValue(file.toFile(), PlayerSaveData.class);
            return Optional.ofNullable(data);
        } catch (IOException e) {
            System.err.println("[mmo-server] Aviso: falha ao ler save de '" + playerName + "': " + e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void saveAsync(PlayerSaveData snapshot) {
        if (snapshot == null || ioExecutor.isShutdown()) {
            return;
        }
        ioExecutor.execute(() -> writeAtomically(snapshot));
    }

    /**
     * Aguarda conclusao das gravacoes pendentes (util em testes e shutdown gracioso).
     */
    public void awaitPendingSaves() {
        try {
            ioExecutor.submit(() -> {
            }).get(5, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void close() {
        ioExecutor.shutdown();
        try {
            if (!ioExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                ioExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ioExecutor.shutdownNow();
        }
    }

    private void writeAtomically(PlayerSaveData snapshot) {
        Path target = resolvePlayerFile(snapshot.name());
        if (target == null) {
            return;
        }
        Path temp = target.resolveSibling(target.getFileName().toString() + ".tmp");
        try {
            Files.createDirectories(playersDir);
            MAPPER.writeValue(temp.toFile(), snapshot);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.err.println("[mmo-server] Erro ao salvar personagem '" + snapshot.name() + "': " + e.getMessage());
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
            }
        }
    }

    Path resolvePlayerFile(String playerName) {
        if (playerName == null || playerName.isBlank()) {
            return null;
        }
        String sanitized = sanitizeKey(playerName);
        if (sanitized.isEmpty()) {
            return null;
        }
        Path resolved = playersDir.resolve(sanitized + ".json").normalize();
        if (!resolved.startsWith(playersDir)) {
            return null;
        }
        return resolved;
    }

    public static String sanitizeKey(String rawName) {
        String lower = rawName.trim().toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
