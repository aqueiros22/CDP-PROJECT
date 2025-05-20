package server;

import java.io.*;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SessionManager {
    private static class SessionInfo implements Serializable {
        private static final long serialVersionUID = 1L;
        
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
    private final Map<String, String> userLastRooms = new ConcurrentHashMap<>();
    private final long sessionDurationMillis = 30 * 60 * 1000; // 30 minutes
    private static final String SESSIONS_FILE = "sessions.dat";

    public SessionManager() {
        loadSessions();
    }
    
    private void loadSessions() {
        File file = new File(SESSIONS_FILE);
        if (!file.exists()) {
            return;
        }

        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            @SuppressWarnings("unchecked")
            Map<String, SessionInfo> loadedSessions = (Map<String, SessionInfo>) in.readObject();
            @SuppressWarnings("unchecked")
            Map<String, String> loadedRooms = (Map<String, String>) in.readObject();
            
            // Only restore non-expired sessions
            long currentTime = System.currentTimeMillis();
            loadedSessions.entrySet().removeIf(entry -> entry.getValue().expiry < currentTime);
            
            tokenToSession.putAll(loadedSessions);
            userLastRooms.putAll(loadedRooms);
            
            System.out.println("Loaded " + tokenToSession.size() + " active sessions from disk.");
        } catch (IOException | ClassNotFoundException e) {
            System.err.println("Error loading sessions: " + e.getMessage());
        }
    }
    
    private void saveSessions() {
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(SESSIONS_FILE))) {
            // Before saving, clean expired sessions
            long currentTime = System.currentTimeMillis();
            tokenToSession.entrySet().removeIf(entry -> entry.getValue().expiry < currentTime);
            
            out.writeObject(tokenToSession);
            out.writeObject(userLastRooms);
        } catch (IOException e) {
            System.err.println("Error saving sessions: " + e.getMessage());
        }
    }

    public String createSession(User user) {
        String token = UUID.randomUUID().toString();
        long expiry = System.currentTimeMillis() + sessionDurationMillis;
        tokenToSession.put(token, new SessionInfo(user, expiry));
        saveSessions();
        return token;
    }
    
    public void setLastRoom(String token, String roomName) {
        SessionInfo info = tokenToSession.get(token);
        if (info != null) {
            info.lastRoom = roomName;
            // Also track by username to support multiple sessions
            if (roomName != null) {
                userLastRooms.put(info.user.getUsername(), roomName);
            }
            saveSessions();
        }
    }

    public String getLastRoom(String token) {
        SessionInfo info = tokenToSession.get(token);
        if (info == null) return null;
        
        // Check if user has a more recent room from another session
        String username = info.user.getUsername();
        String lastRoomByUser = userLastRooms.get(username);
        
        // Prioritize the user's last known room across all sessions
        if (lastRoomByUser != null) {
            info.lastRoom = lastRoomByUser; // Update token's room info
            return lastRoomByUser;
        }
        
        return info.lastRoom;
    }

    public User getUserByToken(String token) {
        SessionInfo info = tokenToSession.get(token);
        if (info == null) return null;
        
        long currentTime = System.currentTimeMillis();
        if (currentTime > info.expiry) {
            tokenToSession.remove(token);
            saveSessions();
            return null;
        }
        
        // Extend session lifetime
        refreshSession(token);
        return info.user;
    }
    
    private void refreshSession(String token) {
        SessionInfo oldInfo = tokenToSession.get(token);
        if (oldInfo != null) {
            // Create new expiry
            long newExpiry = System.currentTimeMillis() + sessionDurationMillis;
            SessionInfo newInfo = new SessionInfo(oldInfo.user, newExpiry);
            newInfo.lastRoom = oldInfo.lastRoom;
            tokenToSession.put(token, newInfo);
            saveSessions();
        }
    }
}