package client;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.util.*;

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
            printLine("Error connecting to game: " +  e.getMessage());
            return;
        }
        System.out.println("=== Chess - Gameplay ===");
        System.out.println("type 'help' to see available commands");

        while (inGame) {
            if (!scanner.hasNextLine()) {
                break;
            }
            String line = scanner.nextLine();
            String[] tokens = line.trim().split("\\s+");
            if (tokens.length == 0 || tokens[0].isBlank()) {
                continue;
            }
            String command = tokens[0].toLowerCase();
            try {
                switch (command) {
                    case "help" -> help();
                    case "redraw" -> redraw();
                    case "leave" -> leave();
                    case "resign" -> resign();
                    case "move" -> move(tokens);
                    case "highlight" -> highlight(tokens);
                    default -> printLine("unknown command. type 'help'");
                }
            }
            catch (Exception e) {
                printLine("Error: " + e.getMessage());
            }
        }
    }

    @Override
    public void notify(ServerMessage message) {
        if (message == null || message.getServerMessageType() == null) {
            return;
        }
        synchronized (uiLock) {
            switch (message.getServerMessageType()) {
                case LOAD_GAME -> {
                    LoadGameMessage loadGame = (LoadGameMessage) message;
                    this.currentGame = loadGame.getGame();
                    System.out.println();
                    renderBoard();
                }
                case NOTIFICATION -> {
                    NotificationMessage notification = (NotificationMessage) message;
                    System.out.println("\nnotification: " + notification.getMessage());
                }
                case ERROR -> {
                    ErrorMessage error = (ErrorMessage) message;
                    System.out.println("\nError: " + error.getErrorMessage());
                }
            }
        }
    }
    private void help() {
        printLine("help - display commands");
        printLine("redraw - draw chess board");
        printLine("move <START> <END> <QUEEN|ROOK|BISHOP|KNIGHT> - make move");
        printLine("highlight <SQUARE> - highlight legal moves");
        printLine("resign - forfeit game");
        printLine("leave - leave game");
    }
    private void redraw() {
        synchronized (uiLock) {
            if (currentGame == null) {
                System.out.println("no board loaded yet");
                return;
            }
            renderBoard();
        }
    }
    private void leave() throws ResponseException {
        server.leave(authToken, gameID);
        inGame = false;
        printLine("left game");
    }
    private void resign() throws ResponseException {
        if (playerColor == null) {
            printLine("observers can't resign");
            return;
        }
        printLine("are you sure you want to resign? (y/n)");
        Scanner scanner = new Scanner(System.in);
        String confirmation = scanner.nextLine();
        if (confirmation.equalsIgnoreCase("y")) {
            printLine("resigned from game");
            server.resign(authToken, gameID);
        }
        else if (confirmation.equalsIgnoreCase("n")) {
            printLine("you did not resign from game");
        }
        else {
            printLine("command not recognized");
        }
    }
    private void move(String[] tokens) throws ResponseException {
        if (playerColor == null) {
            printLine("observers can't move");
            return;
        }
        if (tokens.length < 3) {
            printLine("move <START> <END> <QUEEN|ROOK|BISHOP|KNIGHT>");
            return;
        }
        ChessPosition start = parseSquare(tokens[1]);
        ChessPosition end = parseSquare(tokens[2]);
        ChessPiece.PieceType promotion = tokens.length >= 4 ? parsePromotion(tokens[3]) : null;
        server.makeMove(authToken, gameID, new ChessMove(start, end, promotion));
    }
    private void highlight(String[] tokens) {
        if (tokens.length < 2) {
            printLine("highlight <SQUARE>");
            return;
        }
        ChessGame game = this.currentGame;
        if (game == null) {
            printLine("no board loaded yet");
            return;
        }
        ChessPosition pos = parseSquare(tokens[1]);
        Collection<ChessMove> validMoves = game.validMoves(pos);
        if (validMoves == null) {
            printLine("no piece at " + tokens[1]);
            return;
        }
        Set<ChessPosition> highlights = new HashSet<>();
        highlights.add(pos);
        for (ChessMove move : validMoves) {
            highlights.add(move.getEndPosition());
        }
        synchronized (uiLock) {
            renderBoard(highlights);
        }
    }
    private void renderBoard() {
        if (currentGame == null) {
            System.out.println("waiting for game...");
            return;
        }
        BoardUI.drawBoard(currentGame.getBoard(), playerColor);
    }
    private void renderBoard(Set<ChessPosition> highlighted) {
        if (currentGame == null) {
            System.out.println("waiting for game...");
            return;
        }
        BoardUI.drawBoard(currentGame.getBoard(), highlighted, playerColor);
    }
    private ChessPosition parseSquare(String input) {
        HashMap<Character, Character> letters = new HashMap<>(Map.of(
                'a','h','b','g','c','f','d','e','e','d','f','c','g','b','h','a'
        ));

        if (input == null || input.length() != 2) {
            throw new IllegalArgumentException("invalid square: " + input);
        }
        int col = Character.toLowerCase(input.charAt(0)) - 'a' + 1;
        if (playerColor == ChessGame.TeamColor.WHITE) {
            col = letters.get(Character.toLowerCase(input.charAt(0))) - 'a' + 1;
        }
        if (playerColor == ChessGame.TeamColor.BLACK) {
            col = letters.get(Character.toLowerCase(input.charAt(0))) - 'a' + 1;
        }
        int row = input.charAt(1) - '0';
        if (col < 1 || col > 8 || row < 1 || row > 8) {
            throw new IllegalArgumentException("square out of range: " + input);
        }
        return new ChessPosition(row,col);
    }
    private ChessPiece.PieceType parsePromotion(String piece) {
        return switch (piece.toLowerCase()) {
            case "queen", "q" -> ChessPiece.PieceType.QUEEN;
            case "rook", "r" -> ChessPiece.PieceType.ROOK;
            case "knight", "n" -> ChessPiece.PieceType.KNIGHT;
            case "bishop", "b" -> ChessPiece.PieceType.BISHOP;
            default -> throw new IllegalStateException("invalid promotion piece: " + piece);
        };
    }
    private void printLine(String text) {
        synchronized (uiLock) {
            System.out.println(text);
        }
    }
}
