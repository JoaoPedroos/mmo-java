package com.mmo.server.net;

import com.mmo.server.config.WorldConfig;
import com.mmo.server.config.WorldConfigLoader;
import com.mmo.server.world.GameLoop;
import com.mmo.server.world.GameWorld;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import com.mmo.shared.protocol.PacketCodec;
import com.mmo.shared.protocol.PacketType;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MmoNettyServerTest {

    @Test
    void shouldConnectTwoClientsSyncMovementChatAndSurviveMalformedClientFrame() throws Exception {
        WorldConfig config = WorldConfigLoader.loadDefault();
        GameWorld world = new GameWorld(config, new Random(7L));

        try (GameLoop loop = new GameLoop(world);
             MmoNettyServer server = new MmoNettyServer(world, 0)) {

            loop.start();
            int port = server.start();
            assertTrue(port > 0);

            try (TestClient clientA = TestClient.connect("127.0.0.1", port);
                 TestClient clientB = TestClient.connect("127.0.0.1", port)) {

                // 1. Handshake do Client A
                clientA.send(new Packet.Handshake(1, "KnightA"));
                Packet.LoginSuccess loginA = clientA.awaitPacket(Packet.LoginSuccess.class, p -> true);
                assertNotNull(loginA);

                Packet.EntitySpawn goblinForA = clientA.awaitPacket(
                        Packet.EntitySpawn.class,
                        s -> s.entityType() == EntityType.MONSTER && "Goblin".equals(s.name())
                );
                assertNotNull(goblinForA);

                // 2. Handshake do Client B -> ambos devem ver o spawn mutuo
                clientB.send(new Packet.Handshake(1, "MageB"));
                Packet.LoginSuccess loginB = clientB.awaitPacket(Packet.LoginSuccess.class, p -> true);
                assertNotNull(loginB);

                Packet.EntitySpawn bSeenByA = clientA.awaitPacket(
                        Packet.EntitySpawn.class,
                        s -> s.entityId().equals(loginB.playerEntityId())
                );
                assertNotNull(bSeenByA);

                Packet.EntitySpawn aSeenByB = clientB.awaitPacket(
                        Packet.EntitySpawn.class,
                        s -> s.entityId().equals(loginA.playerEntityId())
                );
                assertNotNull(aSeenByB);

                // 3. Movimento autoritativo de A recebido por B
                clientA.send(new Packet.MoveRequest(1.0f, 50.0f, 0.0f));
                Packet.EntityPosition posASeenByB = clientB.awaitPacket(
                        Packet.EntityPosition.class,
                        pos -> pos.entityId().equals(loginA.playerEntityId()) && pos.x() > 0.0f
                );
                assertNotNull(posASeenByB);
                assertEquals(0.0f, posASeenByB.y(), 1e-5f);

                // 4. Chat com nome autoritativo
                clientA.send(new Packet.ChatMessage("FakeAdmin", "Ola Gludio"));
                Packet.ChatMessage chatOnB = clientB.awaitPacket(Packet.ChatMessage.class, c -> true);
                assertNotNull(chatOnB);
                assertEquals("KnightA", chatOnB.sender());
                assertEquals("Ola Gludio", chatOnB.message());

                // 5. Cliente malicioso envia frame com NaN -> desconectado sem afetar A e B
                try (TestClient rogue = TestClient.connect("127.0.0.1", port)) {
                    byte[] nanMove = ByteBuffer.allocate(4 + 1 + 12)
                            .putInt(13)
                            .put(PacketType.MOVE_REQUEST.opcode())
                            .putFloat(Float.NaN).putFloat(0f).putFloat(0f)
                            .array();
                    rogue.sendRaw(nanMove);
                    assertTrue(rogue.channel.closeFuture().await(3, TimeUnit.SECONDS));
                }

                // 6. Client B desconecta -> Client A recebe ENTITY_DESPAWN
                clientB.close();
                Packet.EntityDespawn despawnB = clientA.awaitPacket(
                        Packet.EntityDespawn.class,
                        d -> d.entityId().equals(loginB.playerEntityId())
                );
                assertNotNull(despawnB);
            }
        }
    }

    private static final class TestClient implements AutoCloseable {
        private final EventLoopGroup group;
        private final Channel channel;
        private final BlockingQueue<Packet> inbound;

        private TestClient(EventLoopGroup group, Channel channel, BlockingQueue<Packet> inbound) {
            this.group = group;
            this.channel = channel;
            this.inbound = inbound;
        }

        static TestClient connect(String host, int port) throws InterruptedException {
            EventLoopGroup group = new NioEventLoopGroup(1);
            BlockingQueue<Packet> queue = new LinkedBlockingQueue<>();
            Bootstrap bootstrap = new Bootstrap()
                    .group(group)
                    .channel(NioSocketChannel.class)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ch.pipeline().addLast(
                                    new LengthFieldBasedFrameDecoder(
                                            PacketCodec.HEADER_SIZE + PacketCodec.MAX_PACKET_SIZE,
                                            0,
                                            PacketCodec.HEADER_SIZE,
                                            0,
                                            0
                                    ),
                                    new PacketDecoder(),
                                    new PacketEncoder(),
                                    new SimpleChannelInboundHandler<Packet>() {
                                        @Override
                                        protected void channelRead0(ChannelHandlerContext ctx, Packet msg) {
                                            queue.offer(msg);
                                        }
                                    }
                            );
                        }
                    });
            Channel ch = bootstrap.connect(host, port).sync().channel();
            return new TestClient(group, ch, queue);
        }

        void send(Packet packet) throws InterruptedException {
            channel.writeAndFlush(packet).sync();
        }

        void sendRaw(byte[] bytes) throws InterruptedException {
            channel.writeAndFlush(Unpooled.wrappedBuffer(bytes)).sync();
        }

        <T extends Packet> T awaitPacket(Class<T> type, Predicate<T> filter) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
            while (System.nanoTime() < deadline) {
                long remainingMs = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()));
                Packet packet = inbound.poll(remainingMs, TimeUnit.MILLISECONDS);
                if (packet == null) {
                    return null;
                }
                if (type.isInstance(packet)) {
                    T cast = type.cast(packet);
                    if (filter.test(cast)) {
                        return cast;
                    }
                }
            }
            return null;
        }

        @Override
        public void close() {
            if (channel.isOpen()) {
                channel.close().syncUninterruptibly();
            }
            group.shutdownGracefully().syncUninterruptibly();
        }
    }
}
