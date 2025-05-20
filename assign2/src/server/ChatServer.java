package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLServerSocket;
import java.io.FileInputStream;
import java.security.KeyStore;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

public class ChatServer {
    private final int port;
    private final UserManager userManager;
    private final RoomManager roomManager;
    private boolean running;
    private final ReadWriteLock serverLock;
    private final SessionManager sessionManager;
    private final boolean useSSL;
    private static final String KEYSTORE_PATH = "server.keystore";
    private static final String KEYSTORE_PASSWORD = "password";

    public ChatServer(int port, boolean useSSL) {
        this.port = port;
        this.userManager = new UserManager();
        this.roomManager = new RoomManager();
        this.serverLock = new ReentrantReadWriteLock();
        this.sessionManager = new SessionManager();
        this.running = false;
        this.useSSL = useSSL;
    }

    public void start() {
        try {
            ServerSocket serverSocket;
            
            if (useSSL) {
                serverSocket = createSSLServerSocket();
                System.out.println("Secure chat server (SSL) started on port " + port);
            } else {
                serverSocket = new ServerSocket(port);
                System.out.println("Chat server started on port " + port);
            }
            
            serverLock.writeLock().lock();
            try {
                running = true;
            } finally {
                serverLock.writeLock().unlock();
            }
            
            while (isRunning()) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    System.out.println("New client connected: " + clientSocket.getInetAddress());
                    
                    // Use regular thread for each client connection
                    new Thread(() -> handleClient(clientSocket)).start();
                } catch (IOException e) {
                    System.err.println("Error accepting client connection: " + e.getMessage());
                }
            }
            
            serverSocket.close();
        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        }
    }
    
    private ServerSocket createSSLServerSocket() throws IOException {
        try {
            // Load the keystore
            KeyStore keystore = KeyStore.getInstance("JKS");
            try (FileInputStream keystoreFile = new FileInputStream(KEYSTORE_PATH)) {
                keystore.load(keystoreFile, KEYSTORE_PASSWORD.toCharArray());
            }
            
            // Create key manager
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(keystore, KEYSTORE_PASSWORD.toCharArray());
            
            // Create trust manager (optional for server)
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(keystore);
            
            // Set up the SSL context
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(kmf.getKeyManagers(), tmf.getTrustManagers(), null);
            
            // Create SSL server socket factory
            SSLServerSocketFactory sslServerSocketFactory = sslContext.getServerSocketFactory();
            
            // Create the SSL server socket
            SSLServerSocket sslServerSocket = (SSLServerSocket) sslServerSocketFactory.createServerSocket(port);
            
            return sslServerSocket;
        } catch (Exception e) {
            System.err.println("Error creating SSL server socket: " + e.getMessage());
            System.err.println("Falling back to regular server socket.");
            return new ServerSocket(port);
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
        boolean useSSL = false;
        
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("-port") && i+1 < args.length) {
                try {
                    port = Integer.parseInt(args[i+1]);
                    i++;
                } catch (NumberFormatException e) {
                    System.err.println("Invalid port number. Using default port 8080.");
                }
            } else if (args[i].equals("-ssl")) {
                useSSL = true;
            }
        }
        
        ChatServer server = new ChatServer(port, useSSL);
        server.start();
    }
} 