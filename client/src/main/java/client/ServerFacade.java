package client;

import chess.ChessBoard;
import chess.ChessGame;
import client.requestsandresults.*;
import com.google.gson.Gson;
import model.GameData;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class ServerFacade
{
    private final HttpClient client;
    private final Gson gson;
    private final String serverUrl;
    private String authToken;
    private int gameID;

    public ServerFacade(String serverUrl) {
        this.client = HttpClient.newHttpClient();
        this.gson = new Gson();
        this.serverUrl = serverUrl;
        this.authToken = "";
        this.gameID = 0;
    }

    public State register(String[] params) {
        if(params.length != 3){
            System.out.println("To register enter your username, password, and email");
            return State.SIGNED_OUT;
        }
        RegisterRequest request = new RegisterRequest(params[0], params[1], params[2]);
        String json = gson.toJson(request);
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + "/user"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        try {
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                RegisterResult result = gson.fromJson(response.body(), RegisterResult.class);
                authToken = result.authToken();
                System.out.println("Registered and Logged In!");
                return State.SIGNED_IN;
            }
            if (response.statusCode() == 403) {
                System.out.println("Username already taken");
            } else {
                System.out.println("Registration failed: " + response.body());
            }
        } catch (Exception e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
        return State.SIGNED_OUT;
    }

    public State login(String[] params) {
        if(params.length != 2){
            System.out.println("To login enter your username and password");
            return State.SIGNED_OUT;
        }
        LogInRequest request = new LogInRequest(params[0], params[1]);
        String json = gson.toJson(request);
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + "/session"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        try {
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                LogInResult result = gson.fromJson(response.body(), LogInResult.class);
                authToken = result.authToken();
                System.out.println("Logged in!");
                return State.SIGNED_IN;
            }
            if (response.statusCode() == 401) {
                System.out.println("Invalid username or password");
            } else {
                System.out.println("Login failed: " + response.body());
            }
        } catch (Exception e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
        return State.SIGNED_OUT;
    }

    public State logout() {
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + "/session"))
                .header("Content-Type", "application/json")
                .header("authorization", authToken)
                .DELETE()
                .build();
        try {
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                authToken = "";
                System.out.println("Logged Out");
                return State.SIGNED_OUT;
            }
            else {
                System.out.println("Logout Failed: " + response.body());
            }
        } catch (Exception e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
        return State.SIGNED_OUT;
    }

    public State create(String[] params) {
        if(params.length != 1){
            System.out.println("To create a game enter a game name");
            return State.SIGNED_IN;
        }
        CreateGameRequest request = new CreateGameRequest(authToken, params[0]);
        String json = gson.toJson(request);
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + "/game"))
                .header("Content-Type", "application/json")
                .header("authorization", authToken)
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        try {
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                int gameID = gson.fromJson(response.body(), CreateGameResult.class).gameID();
                ChessBoard board = new ChessBoard();
                board.resetBoard();
                System.out.println("Game Created!\nGameID: " + gameID);
                return State.SIGNED_IN;
            }
            if (response.statusCode() == 401) {
                System.out.println("You are not authorized");
            } else {
                System.out.println("Create game failed: " + response.body());
            }
        } catch (Exception e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
        return State.SIGNED_IN;
    }

    public State list() {
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + "/game"))
                .header("Content-Type", "application/json")
                .header("authorization", authToken)
                .GET()
                .build();
        try {
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                ListGamesResult result = gson.fromJson(response.body(), ListGamesResult.class);
                if(result.games() == null){
                    System.out.println("There are currently no games");
                    return State.SIGNED_IN;
                }
                int x = 1;
                for(GameData game : result.games()) {
                    System.out.print(x + ". " + game.gameName());
                    if(game.whiteUsername() != null){
                        System.out.print(". White Player: " + game.whiteUsername());
                    }
                    if(game.blackUsername() != null){
                        System.out.print(". Black Player: " + game.blackUsername());//#not racist
                    }
                    System.out.print("\n");
                    x++;
                }
                if(result.games().isEmpty()){
                    System.out.println("There are currently no games");}
                return State.SIGNED_IN;
            }
            if (response.statusCode() == 401) {
                System.out.println("You are not authorized");
            } else {
                System.out.println("List games failed: " + response.body());
            }
        } catch (Exception e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
        return State.SIGNED_IN;
    }

    public State join(String[] params) {
        if(params.length != 2){
            System.out.println("To join a game enter white/black and a gameID.");
            return State.SIGNED_IN;
        }

        ChessGame.TeamColor color;
        try{
            color = ChessGame.TeamColor.valueOf(params[0].toUpperCase());}
        catch (BadRequestException e){
            System.out.println("Invalid team color. Enter white or black");
            return State.SIGNED_IN;
        }

        int requestedGameID;

        try{
            requestedGameID = Integer.parseInt(params[1]);}
        catch(BadRequestException e){
            System.out.println("Invalid GameID");
            return State.SIGNED_IN;
        }

        JoinGameRequest request;
        try{
            request = new JoinGameRequest(authToken, color, requestedGameID);}
        catch(Exception e){
            System.out.println("Invalid team color or gameID");
            return State.SIGNED_IN;
        }

        String json = gson.toJson(request);
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + "/game"))
                .header("Content-Type", "application/json")
                .header("authorization", authToken)
                .PUT(HttpRequest.BodyPublishers.ofString(json))
                .build();
        try {
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                System.out.println("Game joined!");
                gameID = requestedGameID;
                return State.INGAME;
            }
            if (response.statusCode() == 401) {
                System.out.println("You are not authorized");
            }
            else if (response.statusCode() == 403) {
                System.out.println("Position already taken");
            }else {
                Gson gson = new Gson();
                ServerMessage serverMessage = gson.fromJson(response.body(), ServerMessage.class);
                System.out.println("Login failed.\n" + serverMessage.getMessage());
            }
        } catch (Exception e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
        return State.SIGNED_IN;
    }

    public State clear() {
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + "/db"))
                .header("Content-Type", "application/json")
                .DELETE()
                .build();
        try {
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                authToken = "";
                System.out.println("Deleted");
                return State.SIGNED_OUT;
            } else {
                System.out.println("Deletion failed: " + response.body());
            }
        } catch (Exception e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
        return State.SIGNED_OUT;
    }

    public String getAuthToken(){
        return authToken;
    }

    public ChessGame.TeamColor getTurnColor() {
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(serverUrl + "/game/" + gameID))
                .header("Content-Type", "application/json")
                .header("authorization", authToken)
                .GET()
                .build();
        try {
            HttpResponse<String> response = client.send(
                    httpRequest,
                    HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() == 200) {
                GetGameResult result = gson.fromJson(response.body(), GetGameResult.class);
                return result.game().currentTurn();
            }
            if (response.statusCode() == 401) {
                System.out.println("You are not authorized");
            } else {
                System.out.println("Could not retrieve game: " + response.body());
            }
        } catch (Exception e) {
            System.out.println("Could not connect to server: " + e.getMessage());
        }
        return null;
    }
}