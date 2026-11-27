package server;

import org.eclipse.jetty.websocket.api.Session;

public record SessionConnection(Session session) implements Connection {
    @Override
    public boolean isOpen() {
        return session.isOpen();
    }

    @Override
    public void send(String message) throws Exception {
        synchronized(session) {
            session.getRemote().sendString(message);
        }
    }
}
