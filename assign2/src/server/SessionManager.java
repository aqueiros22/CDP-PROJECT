package server;

import java.io.*;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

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

    private final Map<String, SessionInfo> tokenToSession = new HashMap<>();
    private final Map<String, String> userLastRooms = new HashMap<>();
    private final long sessionDurationMillis = 30 * 60 * 1000; // 30 minutes
    private static final String SESSIONS_FILE = "sessions.dat";
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    public SessionManager() {
        loadSessions();
    }
    
    private void loadSessions() {
        File file = new File(SESSIONS_FILE);
        if (!file.exists()) {
            return;
        }

        lock.writeLock().lock();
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
        } finally {
            lock.writeLock().unlock();
        }
    }
    
    private void saveSessions() {
        lock.readLock().lock();
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(SESSIONS_FILE))) {
            // Before saving, clean expired sessions - this should use a write lock temporarily
            cleanExpiredSessions();
            
            out.writeObject(tokenToSession);
            out.writeObject(userLastRooms);
        } catch (IOException e) {
            System.err.println("Error saving sessions: " + e.getMessage());
        } finally {
            lock.readLock().unlock();
        }
    }
    
    private void cleanExpiredSessions() {
        // We need to upgrade to a write lock here
        // Note: This is a simplification. For production code, consider a more sophisticated lock upgrade pattern
        lock.readLock().unlock(); // Release read lock first
        lock.writeLock().lock();  // Acquire write lock
        try {
            long currentTime = System.currentTimeMillis();
            tokenToSession.entrySet().removeIf(entry -> entry.getValue().expiry < currentTime);
        } finally {
            lock.readLock().lock();   // Reacquire read lock
            lock.writeLock().unlock(); // Release write lock
        }
    }

    public String createSession(User user) {
        String token = UUID.randomUUID().toString();
        long expiry = System.currentTimeMillis() + sessionDurationMillis;
        
        lock.writeLock().lock();
        try {
            tokenToSession.put(token, new SessionInfo(user, expiry));
            saveSessions();
        } finally {
            lock.writeLock().unlock();
        }
        return token;
    }
    
    public void setLastRoom(String token, String roomName) {
        lock.writeLock().lock();
        try {
            SessionInfo info = tokenToSession.get(token);
            if (info != null) {
                info.lastRoom = roomName;
                // Also track by username to support multiple sessions
                if (roomName != null) {
                    userLastRooms.put(info.user.getUsername(), roomName);
                }
                saveSessions();
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public String getLastRoom(String token) {
        lock.readLock().lock();
        try {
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
        } finally {
            lock.readLock().unlock();
        }
    }

    public User getUserByToken(String token) {
        lock.writeLock().lock();
        try {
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
        } finally {
            lock.writeLock().unlock();
        }
    }
    
    private void refreshSession(String token) {
        // No need for additional locks since this is called from getUserByToken which already has the write lock
        SessionInfo oldInfo = tokenToSession.get(token);
        if (oldInfo != null) {
            // Create new expiry
            long newExpiry = System.currentTimeMillis() + sessionDurationMillis;
            SessionInfo newInfo = new SessionInfo(oldInfo.user, newExpiry);
            newInfo.lastRoom = oldInfo.lastRoom;
            tokenToSession.put(token, newInfo);
            // Don't call saveSessions() here as it's already called in getUserByToken
        }
    }
}