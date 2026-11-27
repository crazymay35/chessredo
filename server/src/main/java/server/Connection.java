package server;

public interface Connection {
    boolean isOpen();

    void send(String message) throws Exception;
}
