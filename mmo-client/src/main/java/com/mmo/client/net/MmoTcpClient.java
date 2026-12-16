package com.mmo.client.net;

import com.mmo.shared.protocol.Packet;
import com.mmo.shared.protocol.PacketCodec;
import com.mmo.shared.protocol.ProtocolException;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Cliente TCP enxuto e nao-bloqueante para a thread OpenGL.
 *
 * Leitura e escrita ocorrem em threads daemon dedicadas utilizando exatamente
 * o framing Big-Endian de {@link PacketCodec}: [4B bodyLength][1B opcode][payload].
 */
public final class MmoTcpClient implements AutoCloseable {

    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 7777;
    public static final int PROTOCOL_VERSION = 1;
    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 3000;
    private static final int MAX_OUTBOUND_QUEUE = 256;

    private final Socket socket;
    private final DataInputStream input;
    private final OutputStream output;
    private final ConcurrentLinkedQueue<Packet> inboundQueue = new ConcurrentLinkedQueue<>();
    private final BlockingQueue<Packet> outboundQueue = new LinkedBlockingQueue<>(MAX_OUTBOUND_QUEUE);
    private final AtomicBoolean connected = new AtomicBoolean(true);

    private final Thread readerThread;
    private final Thread writerThread;

    private MmoTcpClient(Socket socket) throws IOException {
        this.socket = socket;
        this.input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        this.output = new BufferedOutputStream(socket.getOutputStream());

        this.readerThread = new Thread(this::readLoop, "mmo-client-net-reader");
        this.readerThread.setDaemon(true);
        this.writerThread = new Thread(this::writeLoop, "mmo-client-net-writer");
        this.writerThread.setDaemon(true);

        this.readerThread.start();
        this.writerThread.start();
    }

    public static MmoTcpClient connect(String host, int port) throws IOException {
        return connect(host, port, DEFAULT_CONNECT_TIMEOUT_MS);
    }

    public static MmoTcpClient connect(String host, int port, int connectTimeoutMs) throws IOException {
        Objects.requireNonNull(host, "host");
        if (port <= 0 || port > 65535) {
            throw new IllegalArgumentException("Porta invalida: " + port);
        }
        Socket socket = new Socket();
        socket.setTcpNoDelay(true);
        socket.setKeepAlive(true);
        socket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
        return new MmoTcpClient(socket);
    }

    public boolean send(Packet packet) {
        if (packet == null || !connected.get()) {
            return false;
        }
        return outboundQueue.offer(packet);
    }

    public Packet pollPacket() {
        return inboundQueue.poll();
    }

    public boolean isConnected() {
        return connected.get() && !socket.isClosed();
    }

    private void readLoop() {
        try {
            while (connected.get()) {
                int bodyLength = input.readInt();
                if (bodyLength < 1 || bodyLength > PacketCodec.MAX_PACKET_SIZE) {
                    throw new ProtocolException("Tamanho de frame invalido recebido do servidor: " + bodyLength);
                }

                byte[] frame = new byte[PacketCodec.HEADER_SIZE + bodyLength];
                frame[0] = (byte) (bodyLength >>> 24);
                frame[1] = (byte) (bodyLength >>> 16);
                frame[2] = (byte) (bodyLength >>> 8);
                frame[3] = (byte) bodyLength;
                input.readFully(frame, PacketCodec.HEADER_SIZE, bodyLength);

                Packet decoded = PacketCodec.decode(frame);
                inboundQueue.offer(decoded);
            }
        } catch (EOFException ignored) {
            // Servidor encerrou a conexao normalmente
        } catch (IOException | ProtocolException e) {
            if (connected.get()) {
                System.err.println("[mmo-client] Conexao TCP encerrada: " + e.getMessage());
            }
        } finally {
            disconnectQuietly();
        }
    }

    private void writeLoop() {
        try {
            while (connected.get()) {
                Packet packet = outboundQueue.poll(100, TimeUnit.MILLISECONDS);
                if (packet == null) {
                    continue;
                }
                byte[] frame = PacketCodec.encode(packet);
                output.write(frame);
                output.flush();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | ProtocolException e) {
            if (connected.get()) {
                System.err.println("[mmo-client] Falha ao enviar pacote TCP: " + e.getMessage());
            }
        } finally {
            disconnectQuietly();
        }
    }

    private void disconnectQuietly() {
        if (connected.compareAndSet(true, false)) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public void close() {
        disconnectQuietly();
        writerThread.interrupt();
        try {
            readerThread.join(500);
            writerThread.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
