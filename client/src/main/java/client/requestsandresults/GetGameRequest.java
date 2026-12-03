package client.requestsandresults;

public record GetGameRequest(String authToken, int gameID) {}