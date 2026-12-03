package server.websocket;

import chess.*;
import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import dataaccess.sql.SequelDataAccess;
import io.javalin.websocket.WsConfig;
import com.google.gson.Gson;
import io.javalin.websocket.WsMessageContext;
import model.GameData;
import server.Server;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;
import websocket.messages.ServerMessage.ServerMessageType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static chess.ChessGame.TeamColor.BLACK;
import static chess.ChessGame.TeamColor.WHITE;
import static websocket.commands.UserGameCommand.CommandType.*;

public class WebSocketHandler {

    private final ConnectionManager connectionManager;
    private final DataAccess dataAccess;

    public WebSocketHandler(ConnectionManager connectionManager) throws Exception {
        this.connectionManager = connectionManager;
        this.dataAccess = new SequelDataAccess();
    }

    public void configure(WsConfig ws) {
        ws.onConnect(ctx -> {
            System.out.println("WebSocket client connected");
            ctx.enableAutomaticPings();
        });

        ws.onMessage(ctx -> {
            try {
                String json = ctx.message();
                Gson gson = new Gson();
                UserGameCommand command = gson.fromJson(json, UserGameCommand.class);
                commandHelper(command, ctx);
            } catch(Exception e){
                e.printStackTrace();
            }
        });

        ws.onClose(ctx -> {
            System.out.println("WebSocket client disconnected");
        });

        ws.onError(ctx -> {
            System.out.println("WebSocket error: " + ctx.error());
        });
    }

    private void commandHelper(UserGameCommand command, WsMessageContext ctx) throws IOException, DataAccessException {
        if(command.getCommandType() == CONNECT) {
            connectHelper(command, ctx);}
        else if (command.getCommandType() == MAKE_MOVE) {
            moveHelper(command);}
        else if (command.getCommandType() == LEAVE) {
            resignAndLeaveHelper(command, true);}
        else if (command.getCommandType() == RESIGN) {
            resignAndLeaveHelper(command, false);}
        else if(command.getCommandType() == REDRAW){
            redrawHelper(command);}
        else if(command.getCommandType() == HIGHLIGHT){
            highlightHelper(command);}
    }

    private void connectHelper(UserGameCommand command, WsMessageContext ctx) throws DataAccessException, IOException {
        String authToken = command.getAuthToken();
        if(authToken == null){
            System.out.println("Not authorized");
            return;
        }

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            System.out.println("Username doesn't exist");
            return;
        }

        GameData game = dataAccess.getGame(command.getGameID());
        if(game == null){
            System.out.println("Game doesn't exist");
            return;
        }

        ChessGame.TeamColor teamColor;
        if(username.equals(game.whiteUsername())){
            teamColor = ChessGame.TeamColor.WHITE;}
        else if(username.equals(game.blackUsername())){
            teamColor = BLACK;}
        else{
            teamColor = null;}

        int gameID = game.gameID();

        connectionManager.addConnection(gameID,new Connection(username, ctx, gameID, teamColor));
        String text;
        if(teamColor == WHITE){
            text = username + " has joined as White";}
        else if (teamColor == BLACK){
            text =  username + " has joined as Black";}
        else{
            text = username + " has joined as an Observer";}
        ServerMessage message = new ServerMessage(ServerMessageType.NOTIFICATION, text);
        String json = new Gson().toJson(message);
        connectionManager.sendMessageToOthers(gameID, username, json);
    }

    private void highlightHelper(UserGameCommand command) throws DataAccessException, IOException {
        int gameID = command.getGameID();
        GameData game = dataAccess.getGame(gameID);
        if(game == null) {
            System.out.println("Game doesn't exist");
            return;
        }
        ChessGame chessGame = game.chessGame();
        int[] pos = command.getSquare();
        Collection<ChessMove> moves = chessGame.validMoves(new ChessPosition(pos[0], pos[1]));

        String authToken = command.getAuthToken();
        if(authToken == null){
            System.out.println("Not authorized");
            return;
        }

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            System.out.println("Username doesn't exist");
            return;
        }
        List<ChessPosition> squares = new ArrayList<ChessPosition>();
        for(ChessMove move: moves){
            squares.add(move.getEndPosition());
        }
        String board;
        if(username.equals(game.blackUsername())){
            board = highlightedBoardBlack(chessGame.getBoard(), squares);}
        else{
            board = highlightedBoard(chessGame.getBoard(), squares);}
        ServerMessage message = new ServerMessage(ServerMessageType.NOTIFICATION, board);
        String json = new Gson().toJson(message);
        connectionManager.sendMessageToUser(gameID, username, json);
    }

    private void moveHelper(UserGameCommand command) throws IOException, DataAccessException {
        int gameID = command.getGameID();
        GameData game = dataAccess.getGame(gameID);
        if(game == null) {
            System.out.println("Game doesn't exist");
            return;
        }
        ChessGame chessGame = game.chessGame();
        boolean invalidMove = false;
        GameState state = GameState.NORMAL;
        try{
            chessGame = chessGame.makeMove(command.getMove());
            state = chessGame.getState();
        }
        catch (InvalidMoveException e) {
            invalidMove = true;}

        ChessGame.TeamColor turn = WHITE;
        if(game.currentTurn() == WHITE){
            turn = BLACK;}

        if(!invalidMove){
            dataAccess.updateGame(new GameData(gameID, game.whiteUsername(), game.blackUsername(), game.gameName(), chessGame, turn, false));}

        String authToken = command.getAuthToken();
        if(authToken == null){
            return;}

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            return;}

        if(invalidMove){
            sendError(gameID, username, "Invalid Move");
            return;
        }

        String whiteBoard = dataAccess.getGame(command.getGameID()).chessGame().toString();
        String blackBoard = dataAccess.getGame(command.getGameID()).chessGame().toStringBlack();
        ServerMessage whiteBoardMessage = new ServerMessage(ServerMessageType.LOAD_GAME, whiteBoard);
        ServerMessage blackBoardMessage = new ServerMessage(ServerMessageType.LOAD_GAME, blackBoard);
        String whiteBoardJson = new Gson().toJson(whiteBoardMessage);
        String blackBoardJson = new Gson().toJson(blackBoardMessage);

        ServerMessage whiteMoveMessage = new ServerMessage(ServerMessageType.NOTIFICATION, "White made the move " + command.getMove());
        ServerMessage blackMoveMessage = new ServerMessage(ServerMessageType.NOTIFICATION, "Black made the move " + command.getMove());
        String whiteMoveJson = new Gson().toJson(whiteMoveMessage);
        String blackMoveJson = new Gson().toJson(blackMoveMessage);

        boolean white = username.equals(game.whiteUsername());
        if(white){
            connectionManager.sendMessageToUser(gameID, username, whiteBoardJson);
            String blackUsername = game.blackUsername();
            if(blackUsername != null){
                connectionManager.sendMessageToUser(gameID, blackUsername, blackBoardJson);
                connectionManager.sendMessageToUser(gameID, blackUsername, whiteMoveJson);
            }
            connectionManager.sendMessageToObservers(gameID, whiteBoardJson);
        }
        else{
            connectionManager.sendMessageToOthers(gameID, username, whiteBoardJson);
            connectionManager.sendMessageToOthers(gameID, username, blackMoveJson);
            connectionManager.sendMessageToUser(gameID, username, blackBoardJson);
        }

        if(state == GameState.CHECKMATE){
            if(white){
                ServerMessage blackCheckmate = new ServerMessage(ServerMessageType.NOTIFICATION, "White has checkmated Black!");
                String blackCheckmatedJson = new Gson().toJson(blackCheckmate);
                connectionManager.sendMessageEveryone(gameID, blackCheckmatedJson);
            }
            else{
                ServerMessage whiteCheckmate = new ServerMessage(ServerMessageType.NOTIFICATION, "Black has checkmated White!");
                String whiteCheckmatedJson = new Gson().toJson(whiteCheckmate);
                connectionManager.sendMessageEveryone(gameID, whiteCheckmatedJson);
            }
        }
        else if(state == GameState.CHECK){
            if(white){
                ServerMessage blackCheck = new ServerMessage(ServerMessageType.NOTIFICATION, "White has put Black in check");
                String blackCheckedJson = new Gson().toJson(blackCheck);
                connectionManager.sendMessageEveryone(gameID, blackCheckedJson);
            }
            else{
                ServerMessage whiteCheck = new ServerMessage(ServerMessageType.NOTIFICATION, "Black has put White in check");
                String whiteCheckedJson = new Gson().toJson(whiteCheck);
                connectionManager.sendMessageEveryone(gameID, whiteCheckedJson);
            }
        }
        else if(state == GameState.STALEMATE){
            ServerMessage stalemate = new ServerMessage(ServerMessageType.NOTIFICATION, "Stalemate");
            String stalemateJson = new Gson().toJson(stalemate);
            connectionManager.sendMessageEveryone(gameID, stalemateJson);
        }
    }

    private void redrawHelper(UserGameCommand command) throws IOException, DataAccessException {
        int gameID = command.getGameID();

        String authToken = command.getAuthToken();
        if(authToken == null){
            return;}

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            return;}

        GameData game = dataAccess.getGame(gameID);
        if(game == null){
            sendError(gameID, username, "Game doesn't exist");
            return;
        }

        String board;
        if(username.equals(game.blackUsername())){
            board = dataAccess.getGame(command.getGameID()).chessGame().toStringBlack();}
        else{
            board = dataAccess.getGame(command.getGameID()).chessGame().toString();}

        ServerMessage message = new ServerMessage(ServerMessageType.LOAD_GAME, board);
        String json = new Gson().toJson(message);
        connectionManager.sendMessageToUser(gameID, username, json);
    }

    private void resignAndLeaveHelper(UserGameCommand command, boolean leave) throws IOException, DataAccessException {
        int gameID = command.getGameID();
        GameData game = dataAccess.getGame(gameID);
        if(game == null){
            return;}

        String authToken = command.getAuthToken();
        if(authToken == null){
            System.out.println("Not authorized");
            return;
        }

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            System.out.println("Username doesn't exist");
            return;
        }

        Connection connection = null;
        Set<Connection> cons = connectionManager.getConnections(gameID);
        if (cons != null) {
            for (Connection c : cons) {
                if (c.username().equals(username)) {
                    connection = c;
                    break;
                }
            }
        }

        ServerMessage message;
        if(leave){
            message = new ServerMessage(ServerMessageType.NOTIFICATION, username + " has left the game");
            if(game.whiteUsername() != null && game.whiteUsername().equals(username)){
                dataAccess.updateGame(new GameData(gameID, null, game.blackUsername(), game.gameName(), game.chessGame(), game.currentTurn(), game.ended()));}
            else if(game.blackUsername() != null && game.blackUsername().equals(username)){
                dataAccess.updateGame(new GameData(gameID, game.whiteUsername(), null, game.gameName(), game.chessGame(), game.currentTurn(), game.ended()));}
        }
        else{
            message = new ServerMessage(ServerMessageType.NOTIFICATION, username + " has resigned the game");
            dataAccess.updateGame(new GameData(gameID, game.whiteUsername(), game.blackUsername(), game.gameName(), game.chessGame(), game.currentTurn(), true));
        }

        Gson gson = new Gson();
        String json = gson.toJson(message);

        if (cons != null) {
            for (Connection c : cons) {
                c.session().send(json);
            }
        }
        if(!leave){
            connection.session().send(json);}

        if (connection != null) {
            connectionManager.removeConnection(gameID, connection);}
    }

    public String highlightedBoard(ChessBoard board, Collection<ChessPosition> squares)
    {
        StringBuilder str = new StringBuilder();
        str.append("\u001b[31;100;1m    a  b  c  d  e  f  g  h    \u001b[0m\n");
        for (int i = 7; i >= 0; i--) {
            str.append("\u001b[31;100;1m ").append(i + 1).append(" \u001b[0m");
            for (int x = 0; x < 8; x++) {
                str.append(toStringHelper(i, x, board, squares));}
            str.append("\u001b[31;100;1m ").append(i + 1).append(" \u001b[0m\n");
        }
        str.append("\u001b[31;100;1m    a  b  c  d  e  f  g  h    \u001b[0m");
        return str.toString();
    }

    public String highlightedBoardBlack(ChessBoard board, Collection<ChessPosition> squares) {
        StringBuilder str = new StringBuilder();
        str.append("\u001b[31;100;1m    h  g  f  e  d  c  b  a    \u001b[0m\n");
        for (int i = 0; i < 8; i++) {
            str.append("\u001b[31;100;1m ").append(i + 1).append(" ");
            for (int x = 7; x >= 0; x--) {
                str.append(toStringHelper(i, x, board, squares));}
            str.append("\u001b[31;100;1m ").append(i + 1).append(" \u001b[0m\n");
        }
        str.append("\u001b[31;100;1m    h  g  f  e  d  c  b  a    \u001b[0m");
        return str.toString();
    }

    public String toStringHelper(int i, int x, ChessBoard board, Collection<ChessPosition> squares)
    {
        StringBuilder str = new StringBuilder();
        if(squares.contains(new ChessPosition(i + 1,x + 1))) {
            str.append("\u001b[102m");
        }
        else {
            if ((i + x) % 2 != 0) {
                str.append("\u001b[104m");
            } else {
                str.append("\u001b[44m");
            }
        }
        ChessPiece piece = board.getPiece(i + 1, x + 1);
        if (piece != null) {
            if (piece.getTeamColor() == WHITE) {
                str.append("\u001b[31m");}
            else {
                str.append("\u001b[30m");}
            str.append(" ");
            str.append(piece);
        }
        else {
            str.append("  ");}
        str.append(" ");
        str.append("\u001b[0m");
        return str.toString();
    }

    private void sendError(int gameID, String username, String error) throws IOException {
        ServerMessage message = new ServerMessage(ServerMessageType.ERROR, error);
        String json = new Gson().toJson(message);
        connectionManager.sendMessageToUser(gameID, username, json);
    }
}