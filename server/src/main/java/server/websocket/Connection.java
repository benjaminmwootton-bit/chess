package server.websocket;

import chess.ChessGame;
import io.javalin.websocket.WsContext;

public record Connection(String username, WsContext session, Integer gameID, ChessGame.TeamColor teamColor){}