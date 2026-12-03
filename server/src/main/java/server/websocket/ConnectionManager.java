package server.websocket;

import chess.ChessGame;
import io.javalin.websocket.WsContext;

import java.io.IOException;
import java.util.*;

public class ConnectionManager {

    private final Map<Integer, Set<Connection>> connections = new HashMap<>();

    public void addConnection(Integer gameID, Connection connection) {
        connections.putIfAbsent(gameID, new HashSet<>());
        Set<Connection> cons = connections.get(gameID);
        cons.removeIf(c -> c.username().equals(connection.username()));
        cons.add(connection);
    }

    public void removeConnection(Integer gameID, Connection connection){
        Set<Connection> cons = connections.get(gameID);
        if(cons != null) {
            connections.get(gameID).remove(connection);
            if(cons.isEmpty()){
                connections.remove(gameID);
            }
        }
    }
    public void removeConnection(WsContext ctx) {
        String sessionId = ctx.sessionId();
        for (Integer gameID : new HashSet<>(connections.keySet())) {
            Set<Connection> cons = connections.get(gameID);
            if (cons != null) {
                cons.removeIf(connection -> connection.session().sessionId().equals(sessionId));
                if (cons.isEmpty()) {
                    connections.remove(gameID);}
            }
        }
    }

    public Set<Connection> getConnections(Integer gameID) {
        return connections.get(gameID);
    }

    public void sendMessageToUser(Integer gameID, String username, String message) throws IOException {
        Set<Connection> cons = connections.get(gameID);
        if (cons == null) {
            System.out.println("No connections found");
            return;}
        for (Connection connection : cons) {
            if (connection.username().equals(username)) {
                connection.session().send(message);
                return;
            }
        }
        System.out.println("Could not find user: " + username);
    }

    public void sendMessageToOthers(Integer gameID, String username, String message) throws IOException {
        Set<Connection> cons = connections.get(gameID);
        if (cons == null) {
            return;}
        for (Connection connection : cons) {
            if (!connection.username().equals(username)) {
                connection.session().send(message);}
        }
        if (cons.isEmpty()) {
            connections.remove(gameID);}
    }

    public void sendMessageEveryone(Integer gameID, String message) throws IOException {
        Set<Connection> cons = connections.get(gameID);
        if (cons == null) {
            System.out.println("No connections found");
            return;}
        for (Connection connection : cons) {
            connection.session().send(message);
        }
    }

    public void sendMessageToObservers(Integer gameID, String message) throws IOException {
        Set<Connection> cons = connections.get(gameID);
        if (cons == null) {
            System.out.println("No connections found");
            return;}
        for (Connection connection : cons) {
            if(connection.teamColor() == ChessGame.TeamColor.OBSERVER){
                connection.session().send(message);}
        }
    }
}