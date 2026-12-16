package com.mmo.client.net;

import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import com.mmo.shared.protocol.PacketCodec;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MmoTcpClientTest {

    @Test
    void shouldExchangeFramedPacketsWithTcpPeerIncludingFragmentedReads() throws Exception {
        UUID playerId = UUID.randomUUID();
        UUID goblinId = UUID.randomUUID();
        CompletableFuture<Packet> receivedHandshake = new CompletableFuture<>();
        CompletableFuture<Packet> receivedMove = new CompletableFuture<>();

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            Thread serverThread = new Thread(() -> {
                try (Socket clientSocket = serverSocket.accept()) {
                    DataInputStream in = new DataInputStream(clientSocket.getInputStream());
                    OutputStream out = clientSocket.getOutputStream();

                    receivedHandshake.complete(readFrame(in));

                    // Envia LoginSuccess fragmentado em 2 pedacos para testar reassembly TCP
                    byte[] loginFrame = PacketCodec.encode(new Packet.LoginSuccess(playerId, 0f, 0f, 0f, 0f, 10L));
                    out.write(loginFrame, 0, 7);
                    out.flush();
                    Thread.sleep(20);
                    out.write(loginFrame, 7, loginFrame.length - 7);

                    // Envia EntitySpawn + EntityPosition + EntityDespawn colados no mesmo flush
                    out.write(PacketCodec.encode(new Packet.EntitySpawn(
                            goblinId, EntityType.MONSTER, "Goblin", 10f, 0f, -10f, 0f, EntityState.ACTIVE
                    )));
                    out.write(PacketCodec.encode(new Packet.EntityPosition(goblinId, 11f, 0f, -9f, 0.7f)));
                    out.write(PacketCodec.encode(new Packet.EntityDespawn(goblinId)));
                    out.flush();

                    receivedMove.complete(readFrame(in));
                } catch (Throwable t) {
                    receivedHandshake.completeExceptionally(t);
                    receivedMove.completeExceptionally(t);
                }
            }, "test-loopback-server");
            serverThread.setDaemon(true);
            serverThread.start();

            try (MmoTcpClient client = MmoTcpClient.connect("127.0.0.1", port)) {
                assertTrue(client.isConnected());
                assertTrue(client.send(new Packet.Handshake(1, "ClientTest")));

                assertEquals(new Packet.Handshake(1, "ClientTest"), receivedHandshake.get(3, TimeUnit.SECONDS));

                Packet login = awaitPacket(client);
                assertEquals(new Packet.LoginSuccess(playerId, 0f, 0f, 0f, 0f, 10L), login);

                Packet spawn = awaitPacket(client);
                assertEquals(
                        new Packet.EntitySpawn(goblinId, EntityType.MONSTER, "Goblin", 10f, 0f, -10f, 0f, EntityState.ACTIVE),
                        spawn
                );

                Packet pos = awaitPacket(client);
                assertEquals(new Packet.EntityPosition(goblinId, 11f, 0f, -9f, 0.7f), pos);

                Packet despawn = awaitPacket(client);
                assertEquals(new Packet.EntityDespawn(goblinId), despawn);

                assertTrue(client.send(new Packet.MoveRequest(1.5f, 0f, -2.5f)));
                assertEquals(new Packet.MoveRequest(1.5f, 0f, -2.5f), receivedMove.get(3, TimeUnit.SECONDS));
            }
        }
    }

    @Test
    void shouldDisconnectCleanlyWhenServerSendsOversizedFrameHeader() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            Thread rogueServer = new Thread(() -> {
                try (Socket s = serverSocket.accept()) {
                    byte[] oversizedHeader = ByteBuffer.allocate(4)
                            .putInt(PacketCodec.MAX_PACKET_SIZE + 50)
                            .array();
                    s.getOutputStream().write(oversizedHeader);
                    s.getOutputStream().flush();
                    Thread.sleep(200);
                } catch (Exception ignored) {
                }
            }, "test-rogue-server");
            rogueServer.setDaemon(true);
            rogueServer.start();

            try (MmoTcpClient client = MmoTcpClient.connect("127.0.0.1", port)) {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (client.isConnected() && System.nanoTime() < deadline) {
                    Thread.sleep(10);
                }
                assertFalse(client.isConnected(), "Cliente deve encerrar conexao ao receber frame acima do limite");
            }
        }
    }

    private static Packet readFrame(DataInputStream in) throws Exception {
        int bodyLen = in.readInt();
        byte[] frame = new byte[PacketCodec.HEADER_SIZE + bodyLen];
        frame[0] = (byte) (bodyLen >>> 24);
        frame[1] = (byte) (bodyLen >>> 16);
        frame[2] = (byte) (bodyLen >>> 8);
        frame[3] = (byte) bodyLen;
        in.readFully(frame, PacketCodec.HEADER_SIZE, bodyLen);
        return PacketCodec.decode(frame);
    }

    private static Packet awaitPacket(MmoTcpClient client) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            Packet packet = client.pollPacket();
            if (packet != null) {
                return packet;
            }
            Thread.sleep(5);
        }
        assertNotNull(null, "Timeout aguardando pacote no MmoTcpClient");
        return null;
    }
}
