package client;

import chess.ChessMove;
import model.*;
import com.google.gson.Gson;
import model.*;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;

import java.net.*;
import java.net.http.*;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;

public class ServerFacade {
    private final HttpClient client = HttpClient.newHttpClient();
    private final String serverURL;
    private final Gson gson = new Gson();
    private final int port;
    private WebsocketCommunicator ws;

    public ServerFacade(int port) {
        this.serverURL = "http://localhost:" + port;
        this.port = port;
    }
    public void connect(String authToken, int gameID, ServerMessageObserver observer) throws ResponseException{
        try {
            if (ws != null) {
                ws.close();
                ws = null;
            }
            ws = new WebsocketCommunicator(port, observer);
            var command = new UserGameCommand(UserGameCommand.CommandType.CONNECT, authToken, gameID);
            ws.send(command);
        }
        catch (Exception e) {
            throw new ResponseException(500, e.getMessage());
        }
    }

    public AuthData register(UserData user) throws ResponseException {
        var request = buildRequest("POST","/user", user, null);
        var response = sendRequest(request);
        return handleResponse(response, AuthData.class);
    }
    public AuthData login(UserLoginRequest user) throws ResponseException {
        var request = buildRequest("POST","/session", user, null);
        var response = sendRequest(request);
        return handleResponse(response, AuthData.class);
    }
    public void logout(String authToken) throws ResponseException {
        var request = buildRequest("DELETE","/session", null, authToken);
        var response = sendRequest(request);
        handleResponse(response,null);
    }

    public GameData[] listGames(String authToken) throws ResponseException {
        var request = buildRequest("GET","/game", null, authToken);
        var response = sendRequest(request);
        record ListGamesResponse(GameData[] games) {}
        var listResponse = handleResponse(response, ListGamesResponse.class);
        assert listResponse != null;
        return listResponse.games();
    }
    public GameData createGame(GameCreateRequest game, String authToken) throws ResponseException {
        var request = buildRequest("POST","/game",game,authToken);
        var response = sendRequest(request);
        return handleResponse(response,GameData.class);
    }
    public void joinGame(GameJoinRequest game, String authToken) throws ResponseException {
        var request = buildRequest("PUT","/game",game,authToken);
        var response = sendRequest(request);
        handleResponse(response,null);
    }

    public void clear() throws ResponseException {
        var request = buildRequest("DELETE","/db",null,null);
        var response = sendRequest(request);
        handleResponse(response,null);
    }


    public void makeMove(String authToken, int gameID, ChessMove move) throws ResponseException {
        try {
            requireConnected();
            var command = new MakeMoveCommand(authToken, gameID, move);
            ws.send(command);
        }
        catch (ResponseException e) {
            throw e;
        }
        catch (Exception e) {
            throw new ResponseException(500, e.getMessage());
        }
    }
    public void leave(String authToken, int gameID) throws ResponseException {
        try {
            requireConnected();
            var command = new UserGameCommand(UserGameCommand.CommandType.LEAVE, authToken, gameID);
            ws.send(command);
            ws.close();
            ws = null;
        }
        catch (ResponseException e) {
            throw e;
        }
        catch (Exception e) {
            throw new ResponseException(500, e.getMessage());
        }
    }
    public void resign(String authToken, int gameID) throws ResponseException {
        try {
            requireConnected();
        var command = new UserGameCommand(UserGameCommand.CommandType.RESIGN, authToken, gameID);
            ws.send(command);
        }
        catch (ResponseException e) {
            throw e;
        }
        catch (Exception e) {
            throw new ResponseException(500, e.getMessage());
        }
    }

    private void requireConnected() throws ResponseException {
        if (ws == null) {
            throw new ResponseException(400, "websocket connection not established");
        }
    }

    private HttpRequest buildRequest(String method,String path, Object body, String authToken) {
        var request = HttpRequest.newBuilder().uri(URI.create(serverURL + path)).method(method, makeRequestBody(body));
        if (body != null) {
            request.setHeader("Content-Type","application/json");
        }
        if (authToken != null && !authToken.isBlank()) {
            request.setHeader("Authorization", authToken);
        }
        return request.build();
    }
    private BodyPublisher makeRequestBody(Object request) {
        if (request != null) {
            return BodyPublishers.ofString(gson.toJson(request));
        }
        else {
            return BodyPublishers.noBody();
        }
    }
    private HttpResponse<String> sendRequest(HttpRequest request) throws ResponseException {
        try {
            return client.send(request, BodyHandlers.ofString());
        }
        catch (Exception e) {
            throw new ResponseException(500, e.getMessage());
        }
    }
    private <T> T handleResponse(HttpResponse<String> response, Class<T> responseClass) throws ResponseException {
        var status = response.statusCode();
        var body = response.body();

        if (!isSuccessful(status)) {
            String errorMsg = body;
            try {
                var map = gson.fromJson(body, java.util.Map.class);
                if (map != null && map.containsKey("message")) {
                    errorMsg = (String) map.get("message");
                }
            } catch (Exception ignored) {}

            throw new ResponseException(status, errorMsg);
        }
        if (responseClass != null) {
            return gson.fromJson(body, responseClass);
        }
        return null;
    }
    private boolean isSuccessful(int status) {
        return status / 100 == 2;
    }
}
