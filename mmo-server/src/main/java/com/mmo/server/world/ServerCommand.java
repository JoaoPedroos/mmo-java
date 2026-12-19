package com.mmo.server.world;

import com.mmo.shared.model.EntityState;

import java.util.Objects;
import java.util.UUID;

public sealed interface ServerCommand permits
        ServerCommand.Login,
        ServerCommand.Move,
        ServerCommand.Chat,
        ServerCommand.Attack,
        ServerCommand.Interact,
        ServerCommand.Disconnect,
        ServerCommand.UpdatePlayerState {

    record Login(
            UUID sessionId,
            UUID requestedPlayerId,
            int protocolVersion,
            String clientName,
            EntityState initialState,
            SessionSender sender
    ) implements ServerCommand {
        public Login {
            Objects.requireNonNull(sessionId, "sessionId");
            Objects.requireNonNull(clientName, "clientName");
            Objects.requireNonNull(initialState, "initialState");
            Objects.requireNonNull(sender, "sender");
        }
    }

    record Move(UUID sessionId, float targetX, float targetY, float targetZ) implements ServerCommand {
        public Move {
            Objects.requireNonNull(sessionId, "sessionId");
        }
    }

    record Chat(UUID sessionId, String message) implements ServerCommand {
        public Chat {
            Objects.requireNonNull(sessionId, "sessionId");
            Objects.requireNonNull(message, "message");
        }
    }

    record Attack(UUID sessionId, UUID targetEntityId, short skillId) implements ServerCommand {
        public Attack {
            Objects.requireNonNull(sessionId, "sessionId");
            Objects.requireNonNull(targetEntityId, "targetEntityId");
        }
    }

    record Interact(UUID sessionId, UUID targetEntityId) implements ServerCommand {
        public Interact {
            Objects.requireNonNull(sessionId, "sessionId");
            Objects.requireNonNull(targetEntityId, "targetEntityId");
        }
    }

    record Disconnect(UUID sessionId) implements ServerCommand {
        public Disconnect {
            Objects.requireNonNull(sessionId, "sessionId");
        }
    }

    record UpdatePlayerState(UUID playerId, EntityState newState) implements ServerCommand {
        public UpdatePlayerState {
            Objects.requireNonNull(playerId, "playerId");
            Objects.requireNonNull(newState, "newState");
        }
    }
}
