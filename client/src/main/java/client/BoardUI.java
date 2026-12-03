package client;

import chess.*;

import java.util.HashSet;
import java.util.Set;

import static ui.EscapeSequences.*;

public class BoardUI {
    public static void drawBoard(ChessBoard board, ChessGame.TeamColor playerColor) {
        printHeaders();
        Set<ChessPosition> highlighted = new HashSet<>();
        printChessboard(board, playerColor, highlighted);
        printFooters();
    }
    public static void drawBoard(ChessBoard board, ChessGame.TeamColor playerColor, Set<ChessPosition> highlighted) {
        printHeaders();
        printChessboard(board, playerColor, highlighted);
        printFooters();
    }
    private static void printHeaders() {
        System.out.print(SET_BG_COLOR_WHITE);
        System.out.print(SET_TEXT_COLOR_BLACK);
        System.out.print(SET_TEXT_BOLD);
    }
    private static void printFooters() {
        System.out.print(RESET_BG_COLOR);
        System.out.print(RESET_TEXT_COLOR);
        System.out.print(RESET_TEXT_BOLD_FAINT);
    }
    private static void printChessboardBlack(ChessBoard board, Set<ChessPosition> highlighted) {
        for (int row = 1; row < 9; row++) {
            printFooters();
            System.out.print(row);
            System.out.print(' ');
            printHeaders();
            for (int col = 1; col < 9; col++) {
                var pos = new ChessPosition(row,col);
                if (highlighted.contains(pos)) {
                    System.out.print(SET_BG_COLOR_GREEN);
                }
                else if ((row + col) % 2 == 1) {
                    System.out.print(SET_BG_COLOR_LIGHT_GREY);
                }
                else {
                    System.out.print(SET_BG_COLOR_WHITE);
                }
                if (board.getPiece(pos) != null) {
                    printPiece(board.getPiece(pos));
                }
                else {
                    System.out.print(EMPTY);
                }
            }
            printFooters();
            System.out.print('\n');
        }
        printFooters();
        System.out.print("  A   B   C   D   E   F   G   H \n");

    }
    private static void printChessboardWhite(ChessBoard board, Set<ChessPosition> highlighted) {
        for (int row = 8; row > 0; row--) {
            printFooters();
            System.out.print(9 - row);
            System.out.print(' ');
            printHeaders();
            for (int col = 1; col < 9; col++) {
                var pos = new ChessPosition(9-row,col);
                if (highlighted.contains(pos)) {
                    System.out.print(SET_BG_COLOR_GREEN);
                }
                else if ((row + col) % 2 == 1) {
                    System.out.print(SET_BG_COLOR_LIGHT_GREY);
                }
                else {
                    System.out.print(SET_BG_COLOR_WHITE);
                }
                if (board.getPiece(pos) != null) {
                    printPiece(board.getPiece(pos));
                }
                else {
                    System.out.print(EMPTY);
                }
            }
            printFooters();
            System.out.print('\n');
        }
        printFooters();
        System.out.print("  A   B   C   D   E   F   G   H \n");

    }
    private static void printChessboard(ChessBoard board, ChessGame.TeamColor playerColor, Set<ChessPosition> highlighted) {
        if (playerColor == ChessGame.TeamColor.BLACK) {
            printChessboardBlack(board, highlighted);
        }
        else {
            printChessboardWhite(board, highlighted);
        }
    }
    private static void printPiece(ChessPiece piece) {
        String pieceType = switch (piece.getPieceType()) {
            case ROOK -> piece.getTeamColor() == ChessGame.TeamColor.BLACK ? BLACK_ROOK : WHITE_ROOK;
            case KNIGHT -> piece.getTeamColor() == ChessGame.TeamColor.BLACK ? BLACK_KNIGHT : WHITE_KNIGHT;
            case BISHOP -> piece.getTeamColor() == ChessGame.TeamColor.BLACK ? BLACK_BISHOP : WHITE_BISHOP;
            case QUEEN -> piece.getTeamColor() == ChessGame.TeamColor.BLACK ? BLACK_QUEEN : WHITE_QUEEN;
            case KING -> piece.getTeamColor() == ChessGame.TeamColor.BLACK ? BLACK_KING : WHITE_KING;
            case PAWN -> piece.getTeamColor() == ChessGame.TeamColor.BLACK ? BLACK_PAWN : WHITE_PAWN;
        };
        System.out.print(pieceType);
    }
}
