package com.mmo.server.net;

import com.mmo.server.world.GameWorld;
import com.mmo.server.world.ServerCommand;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.protocol.Packet;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

import java.util.Objects;
import java.util.UUID;

/**
 * Handler de borda por conexao TCP.
 * Valida a direcao permitida dos pacotes e enfileira comandos thread-safe
 * para consumo exclusivo no loop de 20 ticks/s do {@link GameWorld}.
 */
public final class ClientSessionHandler extends SimpleChannelInboundHandler<Packet> {

    private final GameWorld world;
    private final UUID sessionId = UUID.randomUUID();
    private boolean handshakeReceived = false;

    public ClientSessionHandler(GameWorld world) {
        this.world = Objects.requireNonNull(world, "world");
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Packet packet) {
        switch (packet) {
            case Packet.Handshake handshake -> {
                if (handshakeReceived) {
                    ctx.close();
                    return;
                }
                handshakeReceived = true;
                world.enqueue(new ServerCommand.Login(
                        sessionId,
                        null,
                        handshake.protocolVersion(),
                        handshake.clientName(),
                        EntityState.ACTIVE,
                        new NettySessionSender(ctx.channel())
                ));
            }
            case Packet.MoveRequest move -> {
                if (!handshakeReceived) {
                    ctx.close();
                    return;
                }
                world.enqueue(new ServerCommand.Move(
                        sessionId,
                        move.targetX(),
                        move.targetY(),
                        move.targetZ()
                ));
            }
            case Packet.ChatMessage chat -> {
                if (!handshakeReceived) {
                    ctx.close();
                    return;
                }
                world.enqueue(new ServerCommand.Chat(sessionId, chat.message()));
            }
            case Packet.AttackRequest attack -> {
                if (!handshakeReceived) {
                    ctx.close();
                    return;
                }
                world.enqueue(new ServerCommand.Attack(sessionId, attack.targetEntityId(), attack.skillId()));
            }
            case Packet.InteractRequest interact -> {
                if (!handshakeReceived) {
                    ctx.close();
                    return;
                }
                world.enqueue(new ServerCommand.Interact(sessionId, interact.targetEntityId()));
            }
            // Pacotes exclusivamente S -> C recebidos de um cliente sao spoofing/violacao de protocolo
            case Packet.EntityPosition ignored -> ctx.close();
            case Packet.LoginSuccess ignored -> ctx.close();
            case Packet.EntitySpawn ignored -> ctx.close();
            case Packet.EntityDespawn ignored -> ctx.close();
            case Packet.EntityVitals ignored -> ctx.close();
            case Packet.CombatHit ignored -> ctx.close();
            case Packet.PlayerProgression ignored -> ctx.close();
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        if (handshakeReceived) {
            world.enqueue(new ServerCommand.Disconnect(sessionId));
        }
        super.channelInactive(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        System.err.println("[mmo-server] Sessao " + sessionId + " encerrada por erro de protocolo/rede: " + cause.getMessage());
        ctx.close();
    }
}
