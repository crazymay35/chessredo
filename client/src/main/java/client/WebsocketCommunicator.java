package client;

import com.google.gson.Gson;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

public class WebsocketCommunicator implements WebSocket.Listener {
    private final Gson gson = new Gson();
    private final ServerMessageObserver observer;
    private final StringBuilder messageBuffer = new StringBuilder();
    private final WebSocket websocket;

    public WebsocketCommunicator(int port, ServerMessageObserver observer) {
        this.observer = observer;
        URI wsUri = URI.create("ws://localhost:" + port + "/ws");
        this.websocket = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(wsUri,this).join();
    }
    @Override
    public void onOpen(WebSocket webSocket) {
        webSocket.request(1);
    }
    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        messageBuffer.append(data);
        if (last) {
            String fullJson = messageBuffer.toString();
            messageBuffer.setLength(0);
            handleIncomingMessage(fullJson);
        }
        webSocket.request(1);
        return CompletableFuture.completedFuture(null);
    }
    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        messageBuffer.setLength(0);
        return null;
    }
    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        error.printStackTrace();
    }
    private void handleIncomingMessage(String rawJson) {
        ServerMessage message = gson.fromJson(rawJson, ServerMessage.class);
        if (message == null || message.getServerMessageType() == null) {
            return;
        }
        ServerMessage parsed = switch (message.getServerMessageType()) {
            case LOAD_GAME -> gson.fromJson(rawJson, LoadGameMessage.class);
            case NOTIFICATION -> gson.fromJson(rawJson, NotificationMessage.class);
            case ERROR -> gson.fromJson(rawJson, ErrorMessage.class);
        };
        observer.notify(parsed);
    }
    public void send(UserGameCommand command) throws Exception {
        if (websocket == null || websocket.isOutputClosed()) {
            throw new Exception("websocket connection closed");
        }
        String json = gson.toJson(command);
        websocket.sendText(json,true).join();
    }
    public void close() {
        if (websocket != null && !websocket.isOutputClosed()) {
            websocket.sendClose(websocket.NORMAL_CLOSURE, "client closing").join();
        }
    }
}
