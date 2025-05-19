package server;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SessionManager {
    private static class SessionInfo {
        public final User user;
        public final long expiry;
        private String lastRoom;
        public SessionInfo(User user, long expiry) {
            this.user = user;
            this.expiry = expiry;
            this.lastRoom = null;
        }
    }

    private final Map<String, SessionInfo> tokenToSession = new ConcurrentHashMap<>();
    private final long sessionDurationMillis = 30 * 60 * 1000; // 30 minutes

    public String createSession(User user) {
        String token = UUID.randomUUID().toString();
        long expiry = System.currentTimeMillis() + sessionDurationMillis;
        tokenToSession.put(token, new SessionInfo(user, expiry));
        return token;
    }
     public void setLastRoom(String token, String roomName) {
        SessionInfo info = tokenToSession.get(token);
        if (info != null) info.lastRoom = roomName;
    }

    public String getLastRoom(String token) {
        SessionInfo info = tokenToSession.get(token);
        return (info != null) ? info.lastRoom : null;
    }

    public User getUserByToken(String token) {
        SessionInfo info = tokenToSession.get(token);
        if (info == null) return null;
        if (System.currentTimeMillis() > info.expiry) {
            tokenToSession.remove(token);
            return null;
        }
        return info.user;
    }
}