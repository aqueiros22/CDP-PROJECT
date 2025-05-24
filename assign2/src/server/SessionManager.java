package server;

import java.io.*;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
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
    private final Set<String> activeUsers = new HashSet<>(); // Track active users
    private final long sessionDurationMillis = 30 * 60 * 1000; // 30 minutes
    private static final String SESSIONS_FILE = "sessions.dat";
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    public SessionManager() {
        // Clear any active users on startup - this ensures we don't have
        // incorrect state if the server crashed or was shut down improperly
        activeUsers.clear();
        System.out.println("SessionManager initialized - active users set cleared");
        
        loadSessions();
        
        // Perform initial cleanup of expired sessions - use the direct version that doesn't involve lock upgrading
        cleanExpiredSessionsDirect();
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
            
            // Rebuild activeUsers set from valid sessions
            activeUsers.clear();
            for (SessionInfo session : tokenToSession.values()) {
                activeUsers.add(session.user.getUsername());
            }
            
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
    
    private void cleanExpiredSessionsDirect() {
        // Used during initialization when no locks are held
        lock.writeLock().lock();
        try {
            long currentTime = System.currentTimeMillis();
            
            // Keep track of users to remove from active users set
            Set<String> usersToRemove = new HashSet<>();
            
            // Find expired sessions and their users
            tokenToSession.entrySet().removeIf(entry -> {
                if (entry.getValue().expiry < currentTime) {
                    usersToRemove.add(entry.getValue().user.getUsername());
                    return true; // Remove this entry
                }
                return false; // Keep this entry
            });
            
            // Now remove users who no longer have any active sessions
            for (String username : usersToRemove) {
                // Check if this user has any other active sessions
                boolean hasOtherSessions = false;
                for (SessionInfo session : tokenToSession.values()) {
                    if (session.user.getUsername().equals(username)) {
                        hasOtherSessions = true;
                        break;
                    }
                }
                
                // If no other sessions exist, remove from active users
                if (!hasOtherSessions) {
                    activeUsers.remove(username);
                }
            }
        } finally {
            lock.writeLock().unlock();
        }
    }
    
    private void cleanExpiredSessions() {
        // This method is only called from saveSessions which already holds a read lock
        // We need to upgrade to a write lock here
        try {
            lock.readLock().unlock(); // Release read lock first
            lock.writeLock().lock();  // Acquire write lock
            
            long currentTime = System.currentTimeMillis();
            
            // Keep track of users to remove from active users set
            Set<String> usersToRemove = new HashSet<>();
            
            // Find expired sessions and their users
            tokenToSession.entrySet().removeIf(entry -> {
                if (entry.getValue().expiry < currentTime) {
                    usersToRemove.add(entry.getValue().user.getUsername());
                    return true; // Remove this entry
                }
                return false; // Keep this entry
            });
            
            // Now remove users who no longer have any active sessions
            for (String username : usersToRemove) {
                // Check if this user has any other active sessions
                boolean hasOtherSessions = false;
                for (SessionInfo session : tokenToSession.values()) {
                    if (session.user.getUsername().equals(username)) {
                        hasOtherSessions = true;
                        break;
                    }
                }
                
                // If no other sessions exist, remove from active users
                if (!hasOtherSessions) {
                    activeUsers.remove(username);
                }
            }
        } finally {
            lock.readLock().lock();   // Reacquire read lock
            lock.writeLock().unlock(); // Release write lock
        }
    }
    
    // Check if a user is already logged in
    public boolean isUserActive(String username) {
        if (username == null) return false;
        
        // Convert to lowercase for case-insensitive comparison
        String lowercaseUsername = username.toLowerCase();
        
        lock.readLock().lock();
        try {
            for (String activeUser : activeUsers) {
                if (activeUser.toLowerCase().equals(lowercaseUsername)) {
                    return true;
                }
            }
            return false;
        } finally {
            lock.readLock().unlock();
        }
    }

    // Force logout any existing sessions for a user
    private void forceLogoutExistingUserSessions(String username) {
        /* Comentando todo o método para permitir múltiplas sessões
        if (username == null) return;
        
        String lowercaseUsername = username.toLowerCase();
        Set<String> tokensToRemove = new HashSet<>();
        
        // Find all existing sessions for this user
        for (Map.Entry<String, SessionInfo> entry : tokenToSession.entrySet()) {
            if (entry.getValue().user.getUsername().toLowerCase().equals(lowercaseUsername)) {
                tokensToRemove.add(entry.getKey());
            }
        }
        
        // Remove all found sessions
        for (String tokenToRemove : tokensToRemove) {
            System.out.println("FORCE LOGOUT: Removing existing session for user '" + username + "'");
            tokenToSession.remove(tokenToRemove);
        }
        
        // Remove from active users
        for (String activeUser : new HashSet<>(activeUsers)) {
            if (activeUser.toLowerCase().equals(lowercaseUsername)) {
                activeUsers.remove(activeUser);
                System.out.println("FORCE LOGOUT: Removed user '" + activeUser + "' from active users");
            }
        }
        */
        // Método desativado para permitir múltiplas sessões
        System.out.println("Método forceLogoutExistingUserSessions desativado - permitindo múltiplas sessões para: " + username);
    }

    public String createSession(User user) {
        String token = UUID.randomUUID().toString();
        long expiry = System.currentTimeMillis() + sessionDurationMillis;
        
        if (user == null || user.getUsername() == null) {
            return null;
        }
        
        // Agora realmente comentamos a linha que força logout em vez de apenas adicionar um comentário
        
        lock.writeLock().lock();
        try {
            // forceLogoutExistingUserSessions(user.getUsername());  // Comentado para permitir múltiplas sessões
            
            // Add user to active users
            activeUsers.add(user.getUsername());
            System.out.println("User '" + user.getUsername() + "' added to active users set");
            System.out.println("Current active users: " + activeUsers);
            
            // Create session
            tokenToSession.put(token, new SessionInfo(user, expiry));
            saveSessions();
        } finally {
            lock.writeLock().unlock();
        }
        return token;
    }
    
    // Method to explicitly end a session (logout)
    public void endSession(String token) {
        lock.writeLock().lock();
        try {
            SessionInfo info = tokenToSession.remove(token);
            if (info != null) {
                String username = info.user.getUsername();
                System.out.println("Ending session for user: " + username);
                
                // Check if the user has other active sessions
                boolean hasOtherSessions = false;
                for (SessionInfo session : tokenToSession.values()) {
                    if (session.user.getUsername().equals(username)) {
                        hasOtherSessions = true;
                        break;
                    }
                }
                
                // Only remove from active users if this was their last session
                if (!hasOtherSessions) {
                    activeUsers.remove(username);
                    System.out.println("User '" + username + "' removed from active users");
                    System.out.println("Current active users: " + activeUsers);
                } else {
                    System.out.println("User '" + username + "' still has other active sessions");
                }
                
                saveSessions();
            }
        } finally {
            lock.writeLock().unlock();
        }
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
                // Session expired, remove it
                SessionInfo removedInfo = tokenToSession.remove(token);
                
                // Check if user has other sessions
                boolean hasOtherSessions = false;
                for (SessionInfo session : tokenToSession.values()) {
                    if (session.user.getUsername().equals(removedInfo.user.getUsername())) {
                        hasOtherSessions = true;
                        break;
                    }
                }
                
                // If no other sessions, remove from active users
                if (!hasOtherSessions) {
                    activeUsers.remove(removedInfo.user.getUsername());
                }
                
                saveSessions();
                return null;
            }
            
            // Código que forçava logout de outras sessões do mesmo usuário foi removido aqui
            // O código original estava:
            /* 
            // Force logout any other sessions for this user
            String username = info.user.getUsername();
            Set<String> tokensToRemove = new HashSet<>();
            
            // Find all other sessions for this user
            for (Map.Entry<String, SessionInfo> entry : tokenToSession.entrySet()) {
                if (entry.getKey().equals(token)) {
                    // Skip the current token
                    continue;
                }
                
                if (entry.getValue().user.getUsername().toLowerCase().equals(username.toLowerCase())) {
                    tokensToRemove.add(entry.getKey());
                }
            }
            
            // Remove any found sessions
            for (String tokenToRemove : tokensToRemove) {
                System.out.println("FORCE LOGOUT: Removing other session for user '" + username + "'");
                tokenToSession.remove(tokenToRemove);
            }
            */
            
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

    // Check if a user is already logged in with a different token
    public boolean isUserActiveWithOtherToken(String username, String currentToken) {
        if (username == null) return false;
        
        String lowercaseUsername = username.toLowerCase();
        lock.readLock().lock();
        try {
            // Verificar se o usuário tem outras sessões além da atual
            for (Map.Entry<String, SessionInfo> entry : tokenToSession.entrySet()) {
                if (!entry.getKey().equals(currentToken) && 
                    entry.getValue().user.getUsername().toLowerCase().equals(lowercaseUsername)) {
                    return true; // Usuário está ativo com outro token
                }
            }
            return false; // Não há outras sessões para este usuário
        } finally {
            lock.readLock().unlock();
        }
    }
}