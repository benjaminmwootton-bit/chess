package service.requestsandresults;

public record GetGameRequest(String authToken, int gameID) {}