package server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class RoomManager {
    private final Map<String, ChatRoom> rooms;
    private final ReadWriteLock lock;

    public RoomManager() {
        this.rooms = new HashMap<>();
        this.lock = new ReentrantReadWriteLock();
        initializeDefaultRooms();
    }

    private void initializeDefaultRooms() {
        // Create some default rooms
        addRoom(new ChatRoom("General"));
        addRoom(new ChatRoom("Library"));
        addRoom(new AIChatRoom("AI Assistant", "You are a helpful assistant. Answer questions concisely."));
    }

    public void addRoom(ChatRoom room) {
        lock.writeLock().lock();
        try {
            rooms.put(room.getName(), room);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public ChatRoom getRoom(String name) {
        lock.readLock().lock();
        try {
            return rooms.get(name);
        } finally {
            lock.readLock().unlock();
        }
    }

    public boolean roomExists(String name) {
        lock.readLock().lock();
        try {
            return rooms.containsKey(name);
        } finally {
            lock.readLock().unlock();
        }
    }

    public List<String> getRoomNames() {
        lock.readLock().lock();
        try {
            return new ArrayList<>(rooms.keySet());
        } finally {
            lock.readLock().unlock();
        }
    }
} 