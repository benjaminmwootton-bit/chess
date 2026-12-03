package client;

import java.util.Objects;

/**
 * Represents a Message the server can send through a WebSocket
 * <p>
 * Note: You can add to this class, but you should not alter the existing
 * methods.
 */
public record ServerMessage(ServerMessageType serverMessageType, String message) {
    public enum ServerMessageType {
        LOAD_GAME,
        ERROR,
        NOTIFICATION
    }

    public ServerMessage(ServerMessageType serverMessageType, String message) {
        this.serverMessageType = serverMessageType;
        if (serverMessageType == ServerMessageType.ERROR) {
            this.message = null;
        } else {
            this.message = message;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ServerMessage that)) {
            return false;
        }
        return serverMessageType() == that.serverMessageType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(serverMessageType());
    }
}