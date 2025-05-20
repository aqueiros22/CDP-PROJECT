package server;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class UserManager {
    private final Map<String, User> users;
    private final ReadWriteLock lock;
    private static final String USERS_FILE = "users.dat";

    public UserManager() {
        this.users = new ConcurrentHashMap<>();
        this.lock = new ReentrantReadWriteLock();
        loadUsers();
    }

    private void loadUsers() {
        File file = new File(USERS_FILE);
        if (!file.exists()) {
            // Create default users if file doesn't exist
            registerUser("admin", "admin123");
            registerUser("guest", "guest");
            saveUsers();
            return;
        }

        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            Map<String, User> loadedUsers = (Map<String, User>) in.readObject();
            lock.writeLock().lock();
            try {
                users.putAll(loadedUsers);
            } finally {
                lock.writeLock().unlock();
            }
        } catch (IOException | ClassNotFoundException e) {
            System.err.println("Error loading users: " + e.getMessage());
            // Create default users if there's an error
            registerUser("admin", "admin123");
            registerUser("guest", "guest");
            saveUsers();
        }
    }

    private void saveUsers() {
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(USERS_FILE))) {
            lock.readLock().lock();
            try {
                out.writeObject(users);
            } finally {
                lock.readLock().unlock();
            }
        } catch (IOException e) {
            System.err.println("Error saving users: " + e.getMessage());
        }
    }

    public User authenticate(String username, String password) {
        lock.readLock().lock();
        try {
            User user = users.get(username);
            if (user != null && verifyPassword(password, user.getPasswordHash())) {
                return user;
            }
            return null;
        } finally {
            lock.readLock().unlock();
        }
    }

    public User getUser(String username) {
        lock.readLock().lock();
        try {
            return users.get(username);
        } finally {
            lock.readLock().unlock();
        }
    }

    public String[] getAllUsernames() {
        lock.readLock().lock();
        try {
            return users.keySet().toArray(new String[0]);
        } finally {
            lock.readLock().unlock();
        }
    }

    public boolean registerUser(String username, String password) {
        lock.writeLock().lock();
        try {
            if (users.containsKey(username)) {
                return false; // User already exists
            }
            String passwordHash = hashPassword(password);
            users.put(username, new User(username, passwordHash));
            saveUsers(); // Persist the updated users
            return true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public boolean updateUser(User user) {
        lock.writeLock().lock();
        try {
            users.put(user.getUsername(), user);
            saveUsers(); // Persist the updated users
            return true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    private String hashPassword(String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(password.getBytes());
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            // Fallback to plain text if hashing fails
            System.err.println("Error hashing password: " + e.getMessage());
            return password;
        }
    }

    private boolean verifyPassword(String inputPassword, String storedHash) {
        String inputHash = hashPassword(inputPassword);
        return inputHash.equals(storedHash);
    }
} 