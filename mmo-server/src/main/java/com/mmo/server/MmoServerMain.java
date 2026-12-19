package com.mmo.server;

import com.mmo.server.config.SkillCatalog;
import com.mmo.server.config.SkillCatalogLoader;
import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfigLoader;
import com.mmo.server.net.MmoNettyServer;
import com.mmo.server.persistence.JsonPlayerRepository;
import com.mmo.server.world.GameLoop;
import com.mmo.server.world.GameWorld;

import java.nio.file.Path;
import java.util.Random;

public final class MmoServerMain {

    private MmoServerMain() {
    }

    public static void main(String[] args) throws Exception {
        int port = args.length >= 1 ? Integer.parseInt(args[0]) : MmoNettyServer.DEFAULT_PORT;
        WorldConfig config = args.length >= 2
                ? WorldConfigLoader.load(Path.of(args[1]))
                : WorldConfigLoader.loadDefault();
        SkillCatalog skills = SkillCatalogLoader.loadDefault();
        JsonPlayerRepository repository = JsonPlayerRepository.createDefault();

        GameWorld world = new GameWorld(config, skills, new Random(), repository);
        GameLoop loop = new GameLoop(world);
        MmoNettyServer server = new MmoNettyServer(world, port);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.close();
            loop.close();
            world.saveAllPlayersAsync();
            repository.close();
        }, "mmo-server-shutdown"));

        loop.start();
        int boundPort = server.start();
        System.out.println(
                "[mmo-server] Online na porta " + boundPort
                        + " | world=" + config.world().worldId()
                        + " | tickRate=" + world.tickRateHz() + "Hz"
                        + " | mobs=" + world.mobCount()
                        + " | worldObjects=" + world.worldObjectCount()
                        + " | skills=" + skills.skills().size()
                        + " | persistence=JSON-async"
        );

        server.awaitShutdown();
    }
}
