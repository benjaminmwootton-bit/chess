package client.requestsandresults;

public record ObserveGameRequest(String authToken, int gameID) {}