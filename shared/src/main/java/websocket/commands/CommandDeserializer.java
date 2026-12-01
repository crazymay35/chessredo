package websocket.commands;

import com.google.gson.Gson;

/*public class CommandDeserializer {
    private final Gson gson = new Gson();
    public UserGameCommand deserialize(String json) throws Exception {
        UserGameCommand command = gson.fromJson(json, UserGameCommand.class);
        if (command == null || command.getCommandType() == null) {
            throw new Exception("invalid or missing command type");
        }
        return switch (command.getCommandType()) {
            case MAKE_MOVE -> gson.fromJson(json, MakeMoveCommand.class);
            case CONNECT -> command;
            case LEAVE -> command;
            case RESIGN -> command;
        };
    }
}*/
