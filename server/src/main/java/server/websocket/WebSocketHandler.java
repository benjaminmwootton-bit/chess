package server.websocket;

import chess.*;
import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import dataaccess.sql.SequelDataAccess;
import io.javalin.websocket.WsConfig;
import com.google.gson.Gson;
import io.javalin.websocket.WsContext;
import io.javalin.websocket.WsMessageContext;
import model.GameData;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;
import websocket.messages.ServerMessage.ServerMessageType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static chess.ChessGame.TeamColor.*;
import static websocket.commands.UserGameCommand.CommandType.*;

public class WebSocketHandler {

    private final ConnectionManager connectionManager;
    private final DataAccess dataAccess;

    public WebSocketHandler(ConnectionManager connectionManager) throws Exception {
        this.connectionManager = connectionManager;
        this.dataAccess = new SequelDataAccess();
    }

    public void configure(WsConfig ws) {
        ws.onConnect(WsContext::enableAutomaticPings);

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

        ws.onClose(connectionManager::removeConnection);

        ws.onError(ctx -> System.out.println("WebSocket error: " + ctx.error()));
    }

    private void commandHelper(UserGameCommand command, WsMessageContext ctx) throws DataAccessException {
        if(command.getCommandType() == CONNECT) {
            connectHelper(command, ctx);}
        else if (command.getCommandType() == MAKE_MOVE) {
            moveHelper(command, ctx);}
        else if (command.getCommandType() == LEAVE) {
            resignAndLeaveHelper(command, ctx, true);}
        else if (command.getCommandType() == RESIGN) {
            resignAndLeaveHelper(command, ctx, false);}
        else if(command.getCommandType() == REDRAW){
            redrawHelper(command, ctx);}
        else if(command.getCommandType() == HIGHLIGHT){
            highlightHelper(command, ctx);}
    }

    private void connectHelper(UserGameCommand command, WsMessageContext ctx) throws DataAccessException {
        String authToken = command.getAuthToken();
        if(authToken == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Not Authorized");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Username doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        GameData game = dataAccess.getGame(command.getGameID());
        if(game == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Game doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        ChessGame.TeamColor teamColor;
        if(username.equals(game.whiteUsername())){
            teamColor = ChessGame.TeamColor.WHITE;}
        else if(username.equals(game.blackUsername())){
            teamColor = BLACK;}
        else{
            teamColor = OBSERVER;}

        int gameID = game.gameID();

        connectionManager.addConnection(gameID, new Connection(username, ctx, gameID, teamColor));
        ServerMessage loadMessage = new ServerMessage(ServerMessageType.LOAD_GAME, game.chessGame());
        String loadJson = new Gson().toJson(loadMessage);
        connectionManager.sendMessageToUser(gameID, username, loadJson);

        String text;
        if (teamColor == ChessGame.TeamColor.WHITE) {
            text = username + " has joined as White";}
        else if (teamColor == ChessGame.TeamColor.BLACK) {
            text = username + " has joined as Black";}
        else {
            text = username + " has joined as an Observer";}

        ServerMessage message = new ServerMessage(ServerMessageType.NOTIFICATION, text);
        String json = new Gson().toJson(message);

        connectionManager.sendMessageToOthers(gameID, username, json);
    }

    private void highlightHelper(UserGameCommand command, WsMessageContext ctx) throws DataAccessException{
        int gameID = command.getGameID();
        GameData game = dataAccess.getGame(gameID);
        if(game == null) {
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Game doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        String authToken = command.getAuthToken();
        if(authToken == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Not authorized");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Username doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        ChessGame chessGame = game.chessGame();
        int[] pos = command.getSquare();
        if(chessGame.getBoard().getPiece(pos[0],pos[1]) == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Select a square with a piece to highlight");
            String json = new Gson().toJson(errorMessage);
            connectionManager.sendMessageToUser(gameID, username, json);
            return;
        }
        Collection<ChessMove> moves = chessGame.validMoves(new ChessPosition(pos[0], pos[1]));


        List<ChessPosition> squares = new ArrayList<>();
        for(ChessMove move: moves){
            squares.add(move.getEndPosition());
        }
        if(squares.isEmpty()){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "There are no valid moves for that square");
            String json = new Gson().toJson(errorMessage);
            connectionManager.sendMessageToUser(gameID, username, json);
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

    private void moveHelper(UserGameCommand command, WsMessageContext ctx) throws DataAccessException {
        int gameID = command.getGameID();
        GameData game = dataAccess.getGame(gameID);
        if(game == null) {
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Game doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        String authToken = command.getAuthToken();
        if(authToken == null){
            ServerMessage error = new ServerMessage(ServerMessageType.ERROR, "Not authorized");
            ctx.send(new Gson().toJson(error));
            return;
        }

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            ServerMessage error = new ServerMessage(ServerMessageType.ERROR, "Not authorized");
            ctx.send(new Gson().toJson(error));
            return;
        }

        boolean white = username.equals(game.whiteUsername());
        boolean black = username.equals(game.blackUsername());
        if (!white && !black) {
            sendError(gameID, username, "Observers cannot make moves");
            return;
        }

        if ((white && game.currentTurn() != ChessGame.TeamColor.WHITE) || (black && game.currentTurn() != ChessGame.TeamColor.BLACK)) {
            sendError(gameID, username, "It's not your turn");
            return;
        }

        if(game.ended()){
            sendError(gameID, username, "This game has ended");
            return;
        }

        ChessGame chessGame = game.chessGame();
        boolean invalidMove = false;
        GameState state = GameState.NORMAL;

        ChessGame.TeamColor pieceColor = chessGame.getBoard().getPiece(command.getMove().getStartPosition()).getTeamColor();
        if ((white && pieceColor != ChessGame.TeamColor.WHITE) || (black && pieceColor != ChessGame.TeamColor.BLACK)) {
            sendError(gameID, username, "You can't move the other team's pieces");
            return;
        }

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

        if(invalidMove){
            sendError(gameID, username, "Invalid Move");
            return;
        }

        ChessGame updatedGame = dataAccess.getGame(gameID).chessGame();
        ServerMessage whiteBoardMessage = new ServerMessage(ServerMessageType.LOAD_GAME, updatedGame);
        String whiteBoardJson = new Gson().toJson(whiteBoardMessage);

        ServerMessage whiteMoveMessage = new ServerMessage(ServerMessageType.NOTIFICATION, username + " made the move " + command.getMove());
        ServerMessage blackMoveMessage = new ServerMessage(ServerMessageType.NOTIFICATION, username + " made the move " + command.getMove());
        String whiteMoveJson = new Gson().toJson(whiteMoveMessage);
        String blackMoveJson = new Gson().toJson(blackMoveMessage);

        connectionManager.sendMessageToUser(gameID, username, whiteBoardJson);
        if(white){
            String blackUsername = game.blackUsername();
            if(blackUsername != null){
                connectionManager.sendMessageToUser(gameID, blackUsername, whiteBoardJson);
                connectionManager.sendMessageToUser(gameID, blackUsername, whiteMoveJson);
            }
            connectionManager.sendMessageToObservers(gameID, whiteBoardJson);
            connectionManager.sendMessageToObservers(gameID, whiteMoveJson);
        }
        else{
            connectionManager.sendMessageToOthers(gameID, username, whiteBoardJson);
            connectionManager.sendMessageToOthers(gameID, username, blackMoveJson);
        }

        String whiteUsername = game.whiteUsername();
        String blackUsername = game.blackUsername();
        if(state == GameState.CHECKMATE){
            if(white){
                ServerMessage blackCheckmate = new ServerMessage(ServerMessageType.NOTIFICATION, whiteUsername + " has checkmated " + blackUsername + "!");
                String blackCheckmatedJson = new Gson().toJson(blackCheckmate);
                connectionManager.sendMessageEveryone(gameID, blackCheckmatedJson);
            }
            else{
                ServerMessage whiteCheckmate = new ServerMessage(ServerMessageType.NOTIFICATION, blackUsername + " has checkmated White" + whiteUsername +"!");
                String whiteCheckmatedJson = new Gson().toJson(whiteCheckmate);
                connectionManager.sendMessageEveryone(gameID, whiteCheckmatedJson);
            }
        }
        else if(state == GameState.CHECK){
            if(white){
                ServerMessage blackCheck = new ServerMessage(ServerMessageType.NOTIFICATION, whiteUsername + " has put " + blackUsername + " Black in check");
                String blackCheckedJson = new Gson().toJson(blackCheck);
                connectionManager.sendMessageEveryone(gameID, blackCheckedJson);
            }
            else{
                ServerMessage whiteCheck = new ServerMessage(ServerMessageType.NOTIFICATION, blackUsername + " has put " + whiteUsername + " Black in check");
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

    private void redrawHelper(UserGameCommand command, WsMessageContext ctx) throws DataAccessException {
        int gameID = command.getGameID();

        String authToken = command.getAuthToken();
        if(authToken == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Not authorized");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Username doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        GameData game = dataAccess.getGame(gameID);
        if(game == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Game doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        String board;
        if(username.equals(game.blackUsername())){
            board = game.chessGame().toStringBlack();}
        else{
            board = game.chessGame().toString();}

        ServerMessage message = new ServerMessage(ServerMessageType.LOAD_GAME, board);
        String json = new Gson().toJson(message);
        connectionManager.sendMessageToUser(gameID, username, json);
    }

    private void resignAndLeaveHelper(UserGameCommand command, WsMessageContext ctx, boolean leave) throws DataAccessException {
        int gameID = command.getGameID();
        GameData game = dataAccess.getGame(gameID);
        if(game == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Game doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        String authToken = command.getAuthToken();
        if(authToken == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Not authorized");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
            return;
        }

        String username = dataAccess.getUsernameWithAuthToken(authToken);
        if(username == null){
            ServerMessage errorMessage = new ServerMessage(ServerMessageType.ERROR, "Username doesn't exist");
            String errorJson = new Gson().toJson(errorMessage);
            ctx.send(errorJson);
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
        if (leave && connection != null) {
            connectionManager.removeConnection(connection.session());}

        ServerMessage message;
        if(leave){
            message = new ServerMessage(ServerMessageType.NOTIFICATION, username + " has left the game");
            if(game.whiteUsername() != null && game.whiteUsername().equals(username)){
                dataAccess.updateGame(new GameData(gameID, null, game.blackUsername(), game.gameName(), game.chessGame(), game.currentTurn(), game.ended()));}
            else if(game.blackUsername() != null && game.blackUsername().equals(username)){
                dataAccess.updateGame(new GameData(gameID, game.whiteUsername(), null, game.gameName(), game.chessGame(), game.currentTurn(), game.ended()));}
        }
        else{
            if(!username.equals(game.blackUsername()) && !username.equals(game.whiteUsername())){
                sendError(gameID, username, "Observers can't resign");
                return;
            }
            else if(game.ended()){
                sendError(gameID, username, "The game is already over");
                return;
            }
            message = new ServerMessage(ServerMessageType.NOTIFICATION, username + " has resigned the game");
            dataAccess.updateGame(new GameData(gameID, game.whiteUsername(), game.blackUsername(), game.gameName(), game.chessGame(), game.currentTurn(), true));
        }

        Gson gson = new Gson();
        String json = gson.toJson(message);
        if(leave){
            connectionManager.sendMessageToOthers(gameID, username, json);}
        else{
            connectionManager.sendMessageEveryone(gameID, json);}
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

    private void sendError(int gameID, String username, String error) {
        ServerMessage message = new ServerMessage(ServerMessageType.ERROR, error);
        String json = new Gson().toJson(message);
        connectionManager.sendMessageToUser(gameID, username, json);
    }
}