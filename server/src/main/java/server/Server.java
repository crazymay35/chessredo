package server;

import chess.ChessGame;
import chess.ChessMove;
import chess.InvalidMoveException;
import com.google.gson.Gson;
import dataaccess.*;
import dataaccess.memory.AuthDAO;
import dataaccess.memory.GameDAO;
import dataaccess.memory.UserDAO;
import dataaccess.sql.AuthSQL;
import dataaccess.sql.GameSQL;
import dataaccess.sql.UserSQL;
import io.javalin.*;
import io.javalin.json.JavalinGson;
import io.javalin.websocket.*;
import jdk.jshell.spi.ExecutionControlProvider;
import kotlin.TuplesKt;
import model.*;
import service.*;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class Server {

    private final Javalin javalin;
    private final Gson gson = new Gson();
    private final InterfaceUserDAO userDAO;
    private final InterfaceAuthDAO authDAO;
    private final InterfaceGameDAO gameDAO;
    private final Map<Integer, Set<WsContext>> gameSessions = new ConcurrentHashMap<>();
    private final Map<WsContext, Integer> sessionToGame = new ConcurrentHashMap<>();

    public Server() {
        javalin = Javalin.create(config -> {
            config.staticFiles.add("web");
            config.jsonMapper(new JavalinGson());
        });

        // Register your endpoints and exception handlers here. (switch between DAO and SQL)
        InterfaceUserDAO tempUserDAO;
        InterfaceAuthDAO tempAuthDAO;
        InterfaceGameDAO tempGameDAO;
        try {
            tempUserDAO = new UserSQL();
            tempAuthDAO = new AuthSQL();
            tempGameDAO = new GameSQL();
        }
        catch (dataaccess.DataAccessException e) {
            //throw new RuntimeException("Failed to initialize database DAOs", e);
            tempUserDAO = new UserDAO();
            tempAuthDAO = new AuthDAO();
            tempGameDAO = new GameDAO();
        }
        this.userDAO = tempUserDAO;
        this.authDAO = tempAuthDAO;
        this.gameDAO = tempGameDAO;

        UserService userService = new UserService(tempUserDAO,tempAuthDAO);
        GameService gameService = new GameService(tempAuthDAO, tempGameDAO);
        ClearService clearService = new ClearService(tempUserDAO,tempAuthDAO, tempGameDAO);

        registerExceptionHandlers();
        registerHttpRoutes(userService, gameService, clearService);
        registerWebSocketRoutes();
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }
    public void stop() {
        javalin.stop();
    }

    private void registerExceptionHandlers() {
        javalin.exception(UnauthorizedException.class, (e,ctx) -> {
            ctx.status(401);
            ctx.json(Map.of("message", e.getMessage()));
        });
        javalin.exception(BadRequestException.class, (e, ctx) -> {
            ctx.status(400);
            ctx.json(Map.of("message", e.getMessage()));
        });
        javalin.exception(AlreadyTakenException.class, (e,ctx) -> {
            ctx.status(403);
            ctx.json(Map.of("message", e.getMessage()));
        });
        javalin.exception(dataaccess.DataAccessException.class, (e, ctx) -> {
            ctx.status(500);
            ctx.json(Map.of("message", e.getMessage()));
        });
    }
    private void registerHttpRoutes(UserService userService, GameService gameService, ClearService clearService) {
        //DELETE /db
        javalin.delete("/db", ctx -> {
            clearService.clear();
            ctx.status(200);
            ctx.json(Map.of());
        });

        //POST /user
        javalin.post("/user", ctx -> {
            UserData user = gson.fromJson(ctx.body(), UserData.class);
            AuthData auth = userService.register(user);
            ctx.status(200);
            ctx.json(auth);
        });

        //POST /session
        javalin.post("/session", ctx -> {
            UserLoginRequest user = gson.fromJson(ctx.body(), UserLoginRequest.class);
            AuthData auth = userService.login(user);
            ctx.status(200);
            ctx.json(auth);
        });
        //DELETE /session
        javalin.delete("/session", ctx -> {
            String authToken = ctx.header("authorization");
            userService.logout(authToken);
            ctx.status(200);
            ctx.json(Map.of());
        });

        //POST /game
        javalin.post("/game", ctx -> {
            String authToken = ctx.header("authorization");
            GameCreateRequest game = gson.fromJson(ctx.body(), GameCreateRequest.class);
            int gameID = gameService.createGame(authToken,game);
            record GameCreateResponse(int gameID) {}
            ctx.status(200);
            ctx.json(new GameCreateResponse(gameID));
        });
        //PUT /game
        javalin.put("/game", ctx -> {
            String authToken = ctx.header("authorization");
            GameJoinRequest game = gson.fromJson(ctx.body(), GameJoinRequest.class);
            gameService.joinGame(authToken,game);
            ctx.status(200);
            ctx.json(Map.of());
        });
        //GET /game
        javalin.get("/game", ctx -> {
            String authToken = ctx.header("authorization");
            Collection <GameData> gamesList = gameService.listGames(authToken);
            record GameListResponse(Collection<GameData> games) {}
            ctx.status(200);
            ctx.json(new GameListResponse(gamesList));
        });
    }
    private void registerWebSocketRoutes() {
        javalin.ws("/ws", ws -> {
            ws.onConnect(this::onConnect);
            ws.onMessage(this::onMessage);
            ws.onClose(this::onClose);
            ws.onError(this::onError);
        });
    }
    private void onConnect(WsConnectContext ctx) {
        ctx.enableAutomaticPings();
    }
    private void onMessage(WsMessageContext ctx) {
        try {
            String raw = ctx.message();
            UserGameCommand command = gson.fromJson(raw, UserGameCommand.class);
            if (command == null || command.getCommandType() == null || command.getGameID() == null) {
                sendError(ctx, "Error: invalid command");
                return;
            }
            switch (command.getCommandType()) {
                case CONNECT -> handleConnect(ctx, command);
                case MAKE_MOVE -> {
                    MakeMoveCommand moveCommand = gson.fromJson(raw, MakeMoveCommand.class);
                    handleMakeMove(ctx, moveCommand);
                }
                case LEAVE -> handleLeave(ctx, command);
                case RESIGN -> handleResign(ctx, command);
            }
        }
        catch (Exception e) {
            e.printStackTrace();
            String message = e.getMessage();
            sendError(ctx, (message == null || message.isBlank()) ? "failed to process command" :  message);
        }
    }
    private void onClose(WsCloseContext ctx) {
        removeSession(ctx);
    }
    private void onError(WsErrorContext ctx) {
        if (ctx.error() != null) {
            ctx.error().printStackTrace(System.err);
        }
        removeSession(ctx);
    }
    private void handleConnect(WsContext ctx, UserGameCommand command) throws DataAccessException {
        AuthData auth = requireAuth(ctx, command.getAuthToken());
        if (auth == null) {
            return;
        }
        GameData game = requireGame(ctx, command.getGameID());
        if (game == null) {
            return;
        }
        int gameID = command.getGameID();
        gameSessions.computeIfAbsent(gameID, k -> ConcurrentHashMap.newKeySet()).add(ctx);
        sessionToGame.put(ctx, gameID);
        sendJson(ctx, new LoadGameMessage(game.game()));
        String roleDescription = describeRole(auth.username(), game);
        broadCastToGame(gameID, ctx, new NotificationMessage(auth.username() + " connected as " + roleDescription));
    }
    private void handleMakeMove(WsContext ctx, MakeMoveCommand command) throws DataAccessException {
        AuthData auth = requireAuth(ctx, command.getAuthToken());
        if (auth == null) {
            return;
        }
        GameData game = requireGame(ctx, command.getGameID());
        if (game == null) {
            return;
        }
        ChessMove move = command.getMove();
        ChessGame chessGame = game.game();
        if (move == null || chessGame == null) {
            sendError(ctx, "Error: msissing move or game state");
            return;
        }
    if (isGameOver(chessGame)) {
            sendError(ctx, "Error: game is already over");
            return;
        }
        ChessGame.TeamColor turn = chessGame.getTeamTurn();
        String expectedUsername = (turn == ChessGame.TeamColor.WHITE) ? game.whiteUsername() : game.blackUsername();
        if (!auth.username().equals(expectedUsername)) {
            sendError(ctx, "Error: not your turn or you are not playing this side");
            return;
        }
        try {
            chessGame.makeMove(move);
        }
        catch (InvalidMoveException e) {
            sendError(ctx, "Error: invalid move");
            return;
        }
        if (isGameOver(chessGame)) {
            chessGame.setGameOver(true);
        }
        GameData updatedGame = new GameData(game.gameID(), game.whiteUsername(), game.blackUsername(), game.gameName(), chessGame);
        gameDAO.updateGame(updatedGame);
        int gameID = game.gameID();
        broadCastToGame(gameID, null, new LoadGameMessage(updatedGame.game()));
        broadCastToGame(gameID, ctx, new NotificationMessage(auth.username() + " moved " + move));
        if (chessGame.isInCheckmate(ChessGame.TeamColor.WHITE)) {
            broadCastToGame(gameID, null, new NotificationMessage(game.whiteUsername() + " is in checkmate"));
        } else if (chessGame.isInCheckmate(ChessGame.TeamColor.BLACK)) {
            broadCastToGame(gameID, null, new NotificationMessage(game.blackUsername() + " is in checkmate"));
        } else if (chessGame.isInCheck(ChessGame.TeamColor.WHITE)) {
            broadCastToGame(gameID, null, new NotificationMessage(game.whiteUsername() + " is in check"));
        } else if (chessGame.isInCheck(ChessGame.TeamColor.BLACK)) {
            broadCastToGame(gameID, null, new NotificationMessage(game.blackUsername() + " is in check"));
        }
    }
    private void handleLeave(WsContext ctx, UserGameCommand command) throws DataAccessException {
        AuthData auth = requireAuth(ctx, command.getAuthToken());
        if (auth == null) {
            return;
        }
        GameData game = requireGame(ctx, command.getGameID());
        if (game == null) {
            return;
        }
        int gameID = command.getGameID();
        String white = game.whiteUsername();
        String black = game.blackUsername();
        boolean changed = false;
        if (auth.username().equals(white)) {
            white = null;
            changed = true;
        }
        else if (auth.username().equals(black)) {
            black = null;
            changed = true;
        }
        if (changed) {
            GameData updatedGame = new GameData(game.gameID(), white, black, game.gameName(), game.game());
            gameDAO.updateGame(updatedGame);
        }
        removeSession(ctx, gameID);
        broadCastToGame(gameID, ctx, new NotificationMessage(auth.username() + " left the game"));
    }
    private void handleResign(WsContext ctx, UserGameCommand command) throws DataAccessException {
        AuthData auth = requireAuth(ctx, command.getAuthToken());
        if (auth == null) {
            return;
        }
        GameData game = requireGame(ctx, command.getGameID());
        if (game == null) {
            return;
        }
        boolean isWhite = auth.username().equals(game.whiteUsername());
        boolean isBlack = auth.username().equals(game.blackUsername());
        if (!isWhite && !isBlack) {
            sendError(ctx, "Error: observers cannot resign");
            return;
        }
        ChessGame chessGame = game.game();
        if (chessGame == null || isGameOver(chessGame)) {
            sendError(ctx, "Error: game is already over");
            return;
        }
        chessGame.setGameOver(true);
        GameData updatedGame = new GameData(game.gameID(), game.whiteUsername(), game.blackUsername(), game.gameName(), chessGame);
        gameDAO.updateGame(updatedGame);
        broadCastToGame(game.gameID(), null, new NotificationMessage(auth.username() + " resigned from the game"));
    }
    private AuthData requireAuth(WsContext ctx, String authToken) throws DataAccessException {
        if (authToken == null || authToken.isBlank()) {
            sendError(ctx, "Error: unauthorized");
            return null;
        }
        AuthData auth = authDAO.getAuthToken(authToken);
        if (auth == null) {
            sendError(ctx, "Error: unauthorized");
            return null;
        }
        return auth;
    }
    private GameData requireGame(WsContext ctx, int gameID) throws DataAccessException {
        GameData game = gameDAO.getGame(gameID);
        if (game == null) {
            sendError(ctx, "Error: game not found");
            return null;
        }
        return game;
    }
    private String describeRole(String username, GameData game) {
        if (username.equals(game.whiteUsername())) {
            return "WHITE";
        }
        if (username.equals(game.blackUsername())) {
            return "BLACK";
        }
        return "observer";
    }
    private boolean isGameOver(ChessGame chessGame) {
        return chessGame.isGameOver()
                || chessGame.isInCheckmate(ChessGame.TeamColor.WHITE)
                || chessGame.isInCheckmate(ChessGame.TeamColor.BLACK)
                || chessGame.isInStalemate(ChessGame.TeamColor.WHITE)
                || chessGame.isInStalemate(ChessGame.TeamColor.BLACK);
    }
    private void broadCastToGame(int gameID, WsContext exclude, Object messagePayload) {
        Set<WsContext> sessions = gameSessions.get(gameID);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        String json = gson.toJson(messagePayload);
        for (WsContext session : sessions) {
            if (session == null) {
                continue;
            }
            if (exclude != null && session.equals(exclude)) {
                continue;
            }
            safeSend(session, json);
        }
    }
    private void sendJson(WsContext ctx, Object payload) {
        if (ctx == null) {
            return;
        }
        safeSend(ctx, gson.toJson(payload));
    }
    private void safeSend(WsContext ctx, String text) {
        try {
            ctx.send(text);
        }
        catch (Exception e) {
            e.printStackTrace();
            removeSession(ctx);
        }
    }
    private void sendError(WsContext ctx, String message) {
        sendJson(ctx, new ErrorMessage(message));
    }
    private void removeSession(WsContext ctx) {
        Integer gameID = sessionToGame.remove(ctx);
        if (gameID != null) {
            removeSession(ctx, gameID);
        }
        else {
            for (Set<WsContext> set : gameSessions.values()) {
                set.remove(ctx);
            }
        }
    }
    private void removeSession(WsContext ctx, int gameID) {
        sessionToGame.remove(ctx);
        Set<WsContext> set = gameSessions.get(gameID);
        if (set != null) {
            set.remove(ctx);
        }
    }
}