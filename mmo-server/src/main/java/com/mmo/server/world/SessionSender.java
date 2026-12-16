package com.mmo.server.world;

import com.mmo.shared.protocol.Packet;

public interface SessionSender {

    void send(Packet packet);

    void close();
}
