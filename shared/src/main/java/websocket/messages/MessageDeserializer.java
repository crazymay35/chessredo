package websocket.messages;

import com.google.gson.Gson;

/*public class MessageDeserializer {
    private final Gson gson = new Gson();
    public ServerMessage deserialize(String json) throws Exception {
        ServerMessage command = gson.fromJson(json, ServerMessage.class);
        if (command == null || command.getServerMessageType() == null) {
            throw new Exception("invalid or missing command type");
        }
        return switch (command.getServerMessageType()) {
            case LOAD_GAME -> gson.fromJson(json, LoadGameMessage.class);
            case NOTIFICATION -> gson.fromJson(json, NotificationMessage.class);
            case ERROR -> gson.fromJson(json, ErrorMessage.class);
        };
    }
}*/
