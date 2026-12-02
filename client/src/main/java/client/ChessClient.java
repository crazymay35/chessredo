package client;

import chess.ChessGame;
import websocket.messages.LoadGameMessage;
import websocket.messages.ServerMessage;

import java.util.Locale;
import java.util.Scanner;

public class ChessClient implements  ServerMessageObserver {
    private final ServerFacade server;
    private final String authToken;
    private final int gameID;
    private final ChessGame.TeamColor playerColor;
    private final Object uiLock = new Object();
    private volatile ChessGame currentGame;
    private volatile boolean inGame = true;

    public ChessClient(ServerFacade server, String authToken, int gameID, ChessGame.TeamColor playerColor) {
        this.server = server;
        this.authToken = authToken;
        this.gameID = gameID;
        this.playerColor = playerColor;
    }
    public void run() {
        Scanner scanner = new Scanner(System.in);
        try {
            server.connect(authToken, gameID, this);
        }
        catch (ResponseException e) {
            return;
            //print ln)
        }
        System.out.println("=== Chess - Gameplay ===");
        System.out.println("type 'help' to see available commands");

        while (inGame) {
            if (!scanner.hasNextLine()) break;
            String line = scanner.nextLine();
            String[] tokens = line.trim().split("\\s+");
            if (tokens.length == 0 || tokens[0].isBlank()) continue;
            String command = tokens[0].toLowerCase();
            try {
                switch (command) {

                }
            }
            catch (Exception e) {
                //print ln
            }
        }
    }

    @Override
    public void notify(ServerMessage message) {

    }
}
