package server.websocket;

import java.io.IOException;
import java.util.*;

public class ConnectionManager {

    private final Map<Integer, Set<Connection>> connections = new HashMap<>();

    public void addConnection(Integer gameID, Connection connection){
        if(connections.get(gameID) == null){
            HashSet<Connection> cons = new HashSet<>();
            cons.add(connection);
            connections.put(gameID, cons);

            System.out.println("Connections in game: " + connections.get(gameID).size());
        }
        else{
            connections.get(gameID).add(connection);
        }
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
            System.out.println("No connections found");
            return;}
        for (Connection connection : cons) {
            if (!connection.username().equals(username)) {
                connection.session().send(message);
            }
        }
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
            if(connection.teamColor() == null){
                connection.session().send(message);}
        }
    }
}