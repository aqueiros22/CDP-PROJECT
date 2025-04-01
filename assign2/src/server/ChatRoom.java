package server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class ChatRoom {
    protected final String name;
    protected final List<String> messageHistory;
    protected final Map<User, ClientHandlerInterface> users;
    protected final ReadWriteLock roomLock;

    public ChatRoom(String name) {
        this.name = name;
        this.messageHistory = new ArrayList<>();
        this.users = new HashMap<>();
        this.roomLock = new ReentrantReadWriteLock();
    }

    public String getName() {
        return name;
    }

    public void addUser(User user, ClientHandlerInterface handler) {
        roomLock.writeLock().lock();
        try {
            users.put(user, handler);
        } finally {
            roomLock.writeLock().unlock();
        }
    }

    public void removeUser(User user) {
        roomLock.writeLock().lock();
        try {
            users.remove(user);
        } finally {
            roomLock.writeLock().unlock();
        }
    }

    public void broadcastMessage(String message) {
        roomLock.writeLock().lock();
        try {
            messageHistory.add(message);
            
            // Broadcast to all users in the room
            for (ClientHandlerInterface handler : users.values()) {
                handler.sendDirectMessage(message);
            }
        } finally {
            roomLock.writeLock().unlock();
        }
    }

    public List<String> getHistory() {
        roomLock.readLock().lock();
        try {
            return new ArrayList<>(messageHistory);
        } finally {
            roomLock.readLock().unlock();
        }
    }
} 