package service.service;

import chess.ChessGame;
import dataaccess.DataAccessException;
import dataaccess.MemoryDataAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.AlreadyTakenException;
import server.BadRequestException;
import server.UnauthorizedException;
import service.Service;
import service.requestsandresults.*;
import model.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class ServiceTests
{
    private Service service;

    @BeforeEach
    public void setUp() {
        service = new Service(new MemoryDataAccess());
    }

    //Happy cases
    @Test
    void delete() throws DataAccessException {
        var result = service.delete(new DeleteRequest());
        assertTrue(result.deleted());
    }

    @Test
    void register() throws Exception {
        var result = service.register(new RegisterRequest("Ben", "password123", "ben2@gmail.com"));
        assertNotNull(result);
        assertNotNull(result.authToken());
        assertEquals("Ben", result.username());
    }

    @Test
    void logIn() throws Exception {
        var testUser = registerTestUser();
        var result = service.logIn(new LogInRequest(testUser.username(), "password123"));
        assertNotNull(result);
        assertNotNull(result.authToken());
        assertEquals("Ben", result.username());
    }

    @Test
    void logOut() throws Exception {
        var testUser = registerTestUser();
        var result = service.logOut(new LogOutRequest(testUser.authToken()));
        assertNotNull(result);
        assertTrue(result.loggedOut());
    }

    @Test
    void createGame() throws Exception {
        var testUser = registerTestUser();
        var result = service.createGame(new CreateGameRequest(testUser.authToken(),"testGame"));
        assertNotNull(result);
    }

    @Test
    void listGames() throws Exception {
        var testUser = registerTestUser();
        var game1 = service.createGame(new CreateGameRequest(testUser.authToken(),"testGame1"));
        var data1 = new GameData(game1.gameID(),null,null, "testGame1", new ChessGame(), ChessGame.TeamColor.WHITE, false);
        var result = service.listGames(new ListGamesRequest(testUser.authToken()));
        assertNotNull(result);
        assertTrue(result.games().contains(data1));

        var game2 = service.createGame(new CreateGameRequest(testUser.authToken(),"testGame2"));
        var data2 = new GameData(game2.gameID(),null,null, "testGame2", new ChessGame(), ChessGame.TeamColor.WHITE, false);
        result = service.listGames(new ListGamesRequest(testUser.authToken()));
        assertTrue(result.games().contains(data1) && result.games().contains(data2));
    }

    @Test
    void joinGame() throws Exception {
        var testUser = registerTestUser();
        service.createGame(new CreateGameRequest(testUser.authToken(), "testGame"));
        var result = service.joinGame(new JoinGameRequest(testUser.authToken(), ChessGame.TeamColor.WHITE, 1));
        assertNotNull(result);
        assertTrue(result.joined());
    }

    //sad cases
    @Test
    void registerMissingData(){
        assertThrows(BadRequestException.class, () -> service.register(new RegisterRequest(null, "password123", "ben2@gmail.com")));
        assertThrows(BadRequestException.class, () -> service.register(new RegisterRequest("Ben", null, "ben2@gmail.com")));
        assertThrows(BadRequestException.class, () -> service.register(new RegisterRequest("Ben", "password123", null)));
    }

    @Test
    void userAlreadyExists() throws Exception{
        registerTestUser();
        assertThrows(AlreadyTakenException.class, this::registerTestUser);
    }

    @Test
    void loginMissingData() throws Exception{
        registerTestUser();
        assertThrows(BadRequestException.class, () -> service.logIn(new LogInRequest(null, "password123")));
        assertThrows(BadRequestException.class, () -> service.logIn(new LogInRequest("Ben", null)));
    }

    @Test
    void usernamePasswordDontMatch() throws Exception{
        registerTestUser();
        assertThrows(UnauthorizedException.class, () -> service.logIn(new LogInRequest("Ben", "password321")));
    }

    @Test
    void logOutUnauthorized() throws Exception
    {
        registerTestUser();
        assertThrows(UnauthorizedException.class, () -> service.logOut(new LogOutRequest("Life before death")));
    }

    @Test
    void listGamesUnauthorized() {
        assertThrows(UnauthorizedException.class, () -> service.listGames(new ListGamesRequest("Strength before weakness")));
    }

    @Test
    void createGameMissingData() throws Exception {
        var user = registerTestUser();
        assertThrows(BadRequestException.class, () -> service.createGame(new CreateGameRequest(null, "TestGame")));
        assertThrows(BadRequestException.class, () -> service.createGame(new CreateGameRequest(user.authToken(), null)));
    }

    @Test
    void createGameUnauthorized() {
        assertThrows(UnauthorizedException.class, () -> service.createGame(new CreateGameRequest("Journey before destination", "TestGame")));
    }

    @Test
    void joinGameMissingData() throws Exception {
        var user = registerTestUser();
        assertThrows(BadRequestException.class, () -> service.joinGame(new JoinGameRequest(null, ChessGame.TeamColor.WHITE,1)));
        assertThrows(BadRequestException.class, () -> service.joinGame(new JoinGameRequest(user.authToken(), null,1)));
        assertThrows(BadRequestException.class, () -> service.joinGame(new JoinGameRequest(user.authToken(), ChessGame.TeamColor.BLACK,0)));
    }

    @Test
    void joinGameUnauthorized() throws Exception {
        var user = registerTestUser();
        service.createGame(new CreateGameRequest(user.authToken(), "testGame"));
assertThrows(UnauthorizedException.class, () -> service.joinGame(new JoinGameRequest("These words are not accepted", ChessGame.TeamColor.WHITE,1)));
    }

    @Test
    void gameAlreadyTaken() throws Exception {
        var user1 = registerTestUser();
        service.createGame(new CreateGameRequest(user1.authToken(), "testGame"));
        service.joinGame(new JoinGameRequest(user1.authToken(), ChessGame.TeamColor.WHITE, 1));
        var user2 = service.register(new RegisterRequest("Jack", "password321", "jack2@gmail.com"));
        assertThrows(AlreadyTakenException.class, () -> service.joinGame(new JoinGameRequest(user2.authToken(), ChessGame.TeamColor.WHITE,1)));
    }

    private RegisterResult registerTestUser() throws Exception {
        return service.register(new RegisterRequest("Ben", "password123", "ben2@gmail.com"));
    }
}