package server;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class UserManager {
    private final Map<String, User> users;
    private final ReadWriteLock lock;

    public UserManager() {
        this.users = new HashMap<>();
        this.lock = new ReentrantReadWriteLock();
        loadUsers();
    }

    private void loadUsers() {
        // In a real implementation, load users from a file or database
        // For now, add some test users
        addUser(new User("alice", "password1"));
        addUser(new User("bob", "password2"));
        addUser(new User("charlie", "password3"));
    }

    public void addUser(User user) {
        lock.writeLock().lock();
        try {
            users.put(user.getUsername(), user);
        } finally {
            lock.writeLock().unlock();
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

    public User authenticate(String username, String password) {
        lock.readLock().lock();
        try {
            User user = users.get(username);
            if (user != null && user.authenticate(password)) {
                return user;
            }
            return null;
        } finally {
            lock.readLock().unlock();
        }
    }
} 