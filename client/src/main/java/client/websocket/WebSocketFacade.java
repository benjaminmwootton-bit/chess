package client.websocket;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import client.State;
import com.google.gson.Gson;

import exception.ResponseException;
import jakarta.websocket.*;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

public class WebSocketFacade extends Endpoint{

    Session session;
    NotificationHandler notificationHandler;

    public WebSocketFacade(String url, NotificationHandler notificationHandler) throws ResponseException {
        try {
            url = url.replace("http", "ws");
            URI socketURI = new URI(url + "/ws");
            this.notificationHandler = notificationHandler;
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, socketURI);
        } catch (DeploymentException | IOException | URISyntaxException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
    }

    @Override
    public void onOpen(Session session, EndpointConfig config) {
        this.session = session;
        MessageHandler.Whole<String> handler =
                new MessageHandler.Whole<String>() {
                    @Override
                    public void onMessage(String message) {
                        Gson gson = new Gson();
                        ServerMessage serverMessage = gson.fromJson(message, ServerMessage.class);
                        notificationHandler.notify(serverMessage);
                    }
                };
        session.addMessageHandler(String.class, handler);
    }

    public void sendMessage(UserGameCommand command) throws ResponseException {
        try {
            Gson gson = new Gson();
            String json = gson.toJson(command);
            session.getBasicRemote().sendText(json);
        } catch (IOException ex) {
            throw new ResponseException(ResponseException.Code.ServerError, ex.getMessage());
        }
    }

    public void close() throws ResponseException, IOException {
        if(session.isOpen()){
            session.close();}
    }

    public void connect(String authToken, Integer gameID) throws ResponseException, IOException {
        UserGameCommand command = new UserGameCommand(UserGameCommand.CommandType.CONNECT, authToken, gameID);
        sendMessage(command);
    }

    public State redraw(String authToken, int gameID) throws ResponseException {
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.REDRAW, authToken, gameID);
        sendMessage(cmd);
        return State.INGAME;
    }

    public void move(String authToken, Integer gameID, String rawMove) throws ResponseException {
        ChessMove move;
        try{
            move = translateMove(rawMove);}
        catch(Exception e){
            System.out.println(e.getMessage());
            return;
        }
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.MAKE_MOVE, authToken, gameID, move);
        sendMessage(cmd);
    }

    public void movePromotion(String authToken, Integer gameID, String rawMove, String promotion) throws ResponseException {
        ChessMove move;
        try{
            move = translateMove(rawMove);}
        catch(Exception e){
            System.out.println(e.getMessage());
            return;
        }
        ChessMove promotionMove = new ChessMove(move.getStartPosition(),move.getEndPosition(), ChessPiece.PieceType.valueOf(promotion.toUpperCase()));
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.MAKE_MOVE, authToken, gameID, promotionMove);
        sendMessage(cmd);
    }

    public State leave(String authToken, Integer gameID) throws ResponseException {
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.LEAVE, authToken, gameID);
        sendMessage(cmd);
        System.out.println("You have left the game");
        return State.SIGNED_IN;
    }

    public State resign(String authToken, Integer gameID) throws ResponseException {
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.RESIGN, authToken, gameID);
        sendMessage(cmd);
        return State.INGAME;
    }

    public State highlight(String authToken, Integer gameID, String rawSquare) throws ResponseException {
        int[] square;
        try{
            square = translateSquare(rawSquare);}
        catch(Exception e){
            System.out.println(e.getMessage());
            return State.INGAME;
        }
        UserGameCommand cmd = new UserGameCommand(UserGameCommand.CommandType.HIGHLIGHT, authToken, gameID, square);
        sendMessage(cmd);
        return State.INGAME;
    }

    private ChessMove translateMove(String rawMove){
        if (rawMove.length() != 4 || !rawMove.matches("[a-h][1-8][a-h][1-8]")) {
            throw new IllegalArgumentException("Invalid move format. Correct example e2e4");
        }
        int startCol = rawMove.charAt(0) - 'a' + 1;
        int startRow = Character.getNumericValue(rawMove.charAt(1));
        int endCol = rawMove.charAt(2) - 'a' + 1;
        int endRow = Character.getNumericValue(rawMove.charAt(3));

        return new ChessMove(new ChessPosition(startRow,startCol), new ChessPosition(endRow, endCol));
    }

    private int[] translateSquare(String rawSquare){
        if(rawSquare == null || !rawSquare.matches("[a-h][1-8]")){
            throw new IllegalArgumentException("Invalid square format. Correct example e2");
        }
        return new int[]{Character.getNumericValue(rawSquare.charAt(1)), rawSquare.charAt(0) - 'a' + 1};
    }
}