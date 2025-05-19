package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class ChatServer {
    private final int port;
    private final UserManager userManager;
    private final RoomManager roomManager;
    private boolean running;
    private final ReadWriteLock serverLock;
    private final SessionManager sessionManager;

    public ChatServer(int port) {
        this.port = port;
        this.userManager = new UserManager();
        this.roomManager = new RoomManager();
        this.serverLock = new ReentrantReadWriteLock();
        this.sessionManager = new SessionManager();
        this.running = false;
    }

    public void start() {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("Chat server started on port " + port);
            
            serverLock.writeLock().lock();
            try {
                running = true;
            } finally {
                serverLock.writeLock().unlock();
            }
            
            while (isRunning()) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("New client connected: " + clientSocket.getInetAddress());
                
                // Use regular thread for each client connection
                new Thread(() -> handleClient(clientSocket)).start();
            }
        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        }
    }
    
    private boolean isRunning() {
        serverLock.readLock().lock();
        try {
            return running;
        } finally {
            serverLock.readLock().unlock();
        }
    }
    
    private void handleClient(Socket clientSocket) {
        try {
            ClientHandler handler = new ClientHandler(clientSocket, userManager, roomManager, sessionManager);
            handler.handle();
        } catch (Exception e) {
            System.err.println("Error handling client: " + e.getMessage());
        }
    }
    
    public void stop() {
        serverLock.writeLock().lock();
        try {
            running = false;
        } finally {
            serverLock.writeLock().unlock();
        }
    }
    
    public static void main(String[] args) {
        int port = 8080; // Default port
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port number. Using default port 8080.");
            }
        }
        
        ChatServer server = new ChatServer(port);
        server.start();
    }
} 