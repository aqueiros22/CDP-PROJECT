package client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Scanner;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.HashMap;
import java.util.Map;
import java.nio.file.Files;
import java.nio.file.Paths;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.FileInputStream;
import java.security.KeyStore;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.util.Base64;

public class ChatClient {
    private final String serverAddress;
    private final int serverPort;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private boolean connected;
    private String sessionToken = null;
    private String currentUser = null;
    private String currentRoom;
    private static final String TOKENS_DIR = ".session_tokens";
    private final boolean useSSL;
    private static final String TRUSTSTORE_PATH = "client.truststore";
    private static final String TRUSTSTORE_PASSWORD = "password";

    public ChatClient(String serverAddress, int serverPort, boolean useSSL) {
        this.serverAddress = serverAddress;
        this.serverPort = serverPort;
        this.connected = false;
        this.currentRoom = null;
        this.useSSL = useSSL;
        
        // Create tokens directory if it doesn't exist
        try {
            Files.createDirectories(Paths.get(TOKENS_DIR));
        } catch (IOException e) {
            System.err.println("Failed to create tokens directory: " + e.getMessage());
        }
        
        // Create certs directory for certificate login
        try {
            Files.createDirectories(Paths.get(".certs"));
        } catch (IOException e) {
            System.err.println("Failed to create certs directory: " + e.getMessage());
        }
    }

    public void start() {
        try {
            // Connect to server
            connectToServer();

            // Handle user authentication first
            if (!authenticate()) {
                System.out.println("Authentication failed. Exiting...");
                close();
                return;
            }

            // Start message receiver thread AFTER authentication
            Thread receiverThread = new Thread(this::receiveMessages);
            receiverThread.start();

            // Pequena pausa para garantir que mensagens de reconexão sejam exibidas antes da ajuda
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                // Ignorar interrupção
            }
            
            // Main command loop
            Scanner scanner = new Scanner(System.in);
            
            // Mostrar os comandos de ajuda após todas as mensagens de reconexão
            System.out.println("\n"); // Linha em branco para separar melhor
            displayHelp();
            
            while (connected) {
                System.out.print("> ");
                String input = scanner.nextLine();
                
                if (input.equalsIgnoreCase("exit")) {
                    out.println("LOGOUT");
                    break;
                } else if (input.equalsIgnoreCase("help")) {
                    displayHelp();
                } else if (input.equalsIgnoreCase("rooms")) {
                    out.println("LIST_ROOMS");
                } else if (input.startsWith("join ")) {
                    String roomName = input.substring(5);
                    out.println("JOIN_ROOM " + roomName);
                } else if (input.startsWith("create ")) {
                    String roomName = input.substring(7);
                    out.println("CREATE_ROOM " + roomName);
                } else if (input.startsWith("create-ai ")) {
                    String[] parts = input.substring(10).split(" ", 2);
                    if (parts.length == 2) {
                        out.println("CREATE_AI_ROOM " + parts[0] + ":" + parts[1]);
                    } else {
                        System.out.println("Usage: create-ai <room_name> <prompt>");
                    }
                } else if (input.equals("leave")) {
                    out.println("LEAVE_ROOM");
                    currentRoom = null;
                } else if (input.equals("switch-user")) {
                    // Log out and restart the client with a new login
                    out.println("LOGOUT");
                    close();
                    this.sessionToken = null;
                    this.currentUser = null;
                    start();
                    return;
                } else {
                    // If in a room, send as a message
                    if (currentRoom != null) {
                        out.println("SEND_MESSAGE " + input);
                    } else {
                        System.out.println("You are not in a room. Join a room first.");
                    }
                }
            }
            
            scanner.close();
        } catch (IOException e) {
            System.err.println("Error connecting to server: " + e.getMessage());
        } finally {
            close();
        }
    }
    
    private void connectToServer() throws IOException {
        // Close previous connection if it exists
        if (socket != null) {
            close();
        }
        
        // Connect to server
        if (useSSL) {
            try {
                socket = createSSLSocket();
            } catch (Exception e) {
                System.err.println("Error creating SSL socket: " + e.getMessage());
                System.err.println("Falling back to regular socket.");
                socket = new Socket(serverAddress, serverPort);
            }
        } else {
            socket = new Socket(serverAddress, serverPort);
        }
        
        out = new PrintWriter(socket.getOutputStream(), true);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        connected = true;
    }

    private Socket createSSLSocket() throws Exception {
        // Load the trust store
        KeyStore truststore = KeyStore.getInstance("JKS");
        try (FileInputStream truststoreFile = new FileInputStream(TRUSTSTORE_PATH)) {
            truststore.load(truststoreFile, TRUSTSTORE_PASSWORD.toCharArray());
        }
        
        // Create trust manager
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(truststore);
        
        // Set up the SSL context
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, tmf.getTrustManagers(), null);
        
        // Create SSL socket factory
        SSLSocketFactory sslSocketFactory = sslContext.getSocketFactory();
        
        // Create SSL socket
        SSLSocket sslSocket = (SSLSocket) sslSocketFactory.createSocket(serverAddress, serverPort);
        sslSocket.startHandshake();
        
        return sslSocket;
    }

    private String loadTokenForUser(String username) {
        try (BufferedReader reader = new BufferedReader(new FileReader(TOKENS_DIR + "/" + username))) {
            return reader.readLine();
        } catch (IOException e) {
            return null;
        }
    }

    private void saveTokenForUser(String username, String token) {
        try (PrintWriter writer = new PrintWriter(new FileWriter(TOKENS_DIR + "/" + username))) {
            writer.println(token);
        } catch (IOException e) {
            System.err.println("Failed to save token: " + e.getMessage());
        }
    }

    private boolean authenticate() throws IOException {
        String serverPrompt = in.readLine(); // Expect "LOGIN"
        if (!"LOGIN".equals(serverPrompt)) return false;
        
        Scanner scanner = new Scanner(System.in);
        boolean authenticationCompleted = false;
        
        while (!authenticationCompleted) {
            System.out.println("1. Login with username/password");
            System.out.println("2. Choose existing session");
            System.out.println("3. Register new account");
            System.out.println("4. Login with certificate");
            System.out.print("Choice: ");
            String choice = scanner.nextLine();
            
            if (choice.equals("3")) {
                // Register new user
                System.out.print("Enter new username: ");
                String username = scanner.nextLine();
                System.out.print("Enter new password: ");
                String password = scanner.nextLine();
                
                try {
                    out.println("REGISTER");
                    String line = in.readLine();
                    if (!"USERNAME".equals(line)) return false;
                    
                    out.println(username);
                    line = in.readLine();
                    if (!"PASSWORD".equals(line)) return false;
                    
                    out.println(password);
                    line = in.readLine();
                    
                    if ("REGISTER_SUCCESS".equals(line)) {
                        System.out.println("Registration successful!");
                        line = in.readLine(); // Should be AUTH_SUCCESS
                        if ("AUTH_SUCCESS".equals(line)) {
                            String tokenLine = in.readLine();
                            if (tokenLine != null && tokenLine.startsWith("TOKEN ")) {
                                sessionToken = tokenLine.substring(6);
                                currentUser = username;
                                saveTokenForUser(username, sessionToken);
                                System.out.println("Logged in as " + username);
                                return true;
                            }
                        } else if ("USER_ALREADY_LOGGED_IN".equals(line)) {
                            System.out.println("That user is already logged in on another session. Please try again later.");
                            // Read additional error message
                            try {
                                String errorMessage = in.readLine();
                                if (errorMessage != null) {
                                    System.out.println(errorMessage);
                                }
                            } catch (IOException e) {
                                // Ignore if can't read additional message
                            }
                        }
                    } else {
                        System.out.println("Registration failed. Username may already exist.");
                    }
                } catch (IOException e) {
                    System.out.println("Connection error: " + e.getMessage());
                    System.out.println("Reconnecting to server...");
                    
                    // Reconnect to server
                    connectToServer();
                    serverPrompt = in.readLine(); // Read LOGIN prompt again
                    if (!"LOGIN".equals(serverPrompt)) return false;
                }
                continue;
            } else if (choice.equals("4")) {
                // Certificate login
                File certsDir = new File(".certs");
                if (!certsDir.exists()) {
                    certsDir.mkdir();
                }
                
                File[] certFiles = certsDir.listFiles((dir, name) -> name.endsWith(".cert"));
                if (certFiles == null || certFiles.length == 0) {
                    System.out.println("No certificates found. Please place your certificate file in the .certs directory.");
                    continue;
                }
                
                System.out.println("Available certificates:");
                for (int i = 0; i < certFiles.length; i++) {
                    System.out.println((i + 1) + ". " + certFiles[i].getName().replace(".cert", ""));
                }
                
                System.out.print("Select a certificate (number) or 0 to go back: ");
                int certChoice;
                try {
                    certChoice = Integer.parseInt(scanner.nextLine());
                    if (certChoice == 0) {
                        continue;
                    }
                    if (certChoice < 1 || certChoice > certFiles.length) {
                        System.out.println("Invalid selection.");
                        continue;
                    }
                } catch (NumberFormatException e) {
                    System.out.println("Invalid input. Please enter a number.");
                    continue;
                }
                
                try {
                    String certContent = readCertificateFile(certFiles[certChoice - 1]);
                    
                    out.println("CERTIFICATE");
                    out.println(certContent);
                    
                    String result = in.readLine();
                    if ("AUTH_SUCCESS".equals(result)) {
                        String tokenLine = in.readLine();
                        if (tokenLine != null && tokenLine.startsWith("TOKEN ")) {
                            sessionToken = tokenLine.substring(6);
                            // Extract username from certificate (simplified)
                            currentUser = certFiles[certChoice - 1].getName().replace(".cert", "");
                            saveTokenForUser(currentUser, sessionToken);
                            System.out.println("Logged in with certificate as " + currentUser);
                            return true;
                        }
                    } else if ("USER_ALREADY_LOGGED_IN".equals(result)) {
                        System.out.println("That user is already logged in on another session. Please try again later.");
                        // Read additional error message
                        try {
                            String errorMessage = in.readLine();
                            if (errorMessage != null) {
                                System.out.println(errorMessage);
                            }
                        } catch (IOException e) {
                            // Ignore if can't read additional message
                        }
                    } else {
                        System.out.println("Certificate authentication failed.");
                    }
                } catch (IOException e) {
                    System.out.println("Error reading certificate or connection error: " + e.getMessage());
                    System.out.println("Reconnecting to server...");
                    
                    // Reconnect to server
                    connectToServer();
                    serverPrompt = in.readLine(); // Read LOGIN prompt again
                    if (!"LOGIN".equals(serverPrompt)) return false;
                }
                continue;
            } else if (choice.equals("2")) {
                // List available users
                File tokensDir = new File(TOKENS_DIR);
                File[] files = tokensDir.listFiles();
                if (files == null || files.length == 0) {
                    System.out.println("No saved sessions found.");
                    continue; // Go back to login options
                }
                
                System.out.println("Available sessions:");
                for (int i = 0; i < files.length; i++) {
                    System.out.println((i + 1) + ". " + files[i].getName());
                }
                
                System.out.print("Select a session (number) or 0 to go back: ");
                int sessionChoice;
                try {
                    sessionChoice = Integer.parseInt(scanner.nextLine());
                    if (sessionChoice == 0) {
                        continue; // Go back to login options
                    }
                    if (sessionChoice < 1 || sessionChoice > files.length) {
                        System.out.println("Invalid selection.");
                        continue; // Go back to login options
                    }
                } catch (NumberFormatException e) {
                    System.out.println("Invalid input. Please enter a number.");
                    continue; // Go back to login options
                }
                
                currentUser = files[sessionChoice - 1].getName();
                sessionToken = loadTokenForUser(currentUser);
                
                try {
                    out.println("TOKEN");
                    out.println(sessionToken);
                    String result = in.readLine();
                    if ("AUTH_SUCCESS".equals(result)) {
                        System.out.println("Logged in as " + currentUser);
                        
                        // Com login por token, podemos ser automaticamente colocados em uma sala
                        // Vamos tentar ler possíveis mensagens ROOM_JOINED
                        try {
                            socket.setSoTimeout(1000); // Timeout de 1 segundo
                            String roomMessage = in.readLine();
                            if (roomMessage != null && roomMessage.startsWith("ROOM_JOINED ")) {
                                currentRoom = roomMessage.substring(12);
                              
                                System.out.println("Reconnected to room: " + currentRoom);
                               
                                
                                // Ler possíveis mensagens de histórico
                                while (true) {
                                    socket.setSoTimeout(500); // Timeout menor para mensagens subsequentes
                                    try {
                                        String historyMessage = in.readLine();
                                        if (historyMessage != null && historyMessage.startsWith("HISTORY ")) {
                                            System.out.println(historyMessage.substring(8));
                                        } else {
                                            // Se não for mensagem de histórico, retornamos à leitura normal
                                            break;
                                        }
                                    } catch (Exception e) {
                                        // Timeout, sem mais mensagens de história para ler
                                        break;
                                    }
                                }
                            }
                        } catch (Exception e) {
                            // Timeout, não entramos em nenhuma sala
                            currentRoom = null;
                        } finally {
                            socket.setSoTimeout(0); // Voltar para bloqueio infinito
                        }
                        
                        return true;
                    } else if ("USER_ALREADY_LOGGED_IN".equals(result)) {
                        System.out.println("That user is already logged in on another session. Please try again later.");
                        // Read additional error message
                        try {
                            String errorMessage = in.readLine();
                            if (errorMessage != null) {
                                System.out.println(errorMessage);
                            }
                        } catch (IOException e) {
                            // Ignore if can't read additional message
                        }
                    } else {
                        System.out.println("Session expired. Please log in again.");
                        // Delete invalid token
                        new File(TOKENS_DIR + "/" + currentUser).delete();
                        sessionToken = null;
                        currentUser = null;
                        
                        // Reconnect to server because the connection has been closed
                        connectToServer();
                        serverPrompt = in.readLine(); // Read LOGIN prompt again
                        if (!"LOGIN".equals(serverPrompt)) return false;
                    }
                    
                    continue; // Go back to login options
                } catch (IOException e) {
                    System.out.println("Connection error: " + e.getMessage());
                    System.out.println("Reconnecting to server...");
                    
                    // Reconnect to server
                    connectToServer();
                    serverPrompt = in.readLine(); // Read LOGIN prompt again
                    if (!"LOGIN".equals(serverPrompt)) return false;
                    
                    continue; // Go back to login options
                }
            } else if (choice.equals("1")) {
                // Normal username/password login
                try {
                    out.println("USERNAME");
                    String line = in.readLine();
                    if (!"USERNAME".equals(line)) return false;
                    
                    System.out.print("Username: ");
                    String username = scanner.nextLine();
                    currentUser = username;
                    
                    out.println(username);
                    line = in.readLine();
                    if (!"PASSWORD".equals(line)) return false;
                    
                    System.out.print("Password: ");
                    String password = scanner.nextLine();
                    out.println(password);
                    
                    line = in.readLine();
                    if ("AUTH_SUCCESS".equals(line)) {
                        // Read token
                        String tokenLine = in.readLine();
                        if (tokenLine != null && tokenLine.startsWith("TOKEN ")) {
                            sessionToken = tokenLine.substring(6);
                            saveTokenForUser(username, sessionToken);
                        }
                        System.out.println("Logged in as " + username);
                        return true;
                    } else if ("USER_ALREADY_LOGGED_IN".equals(line)) {
                        System.out.println("That user is already logged in on another session. Please try again later.");
                        // Read additional error message
                        try {
                            String errorMessage = in.readLine();
                            if (errorMessage != null) {
                                System.out.println(errorMessage);
                            }
                        } catch (IOException e) {
                            // Ignore if can't read additional message
                        }
                        currentUser = null;
                    } else {
                        System.out.println("Invalid username or password. Please try again.");
                        currentUser = null;
                    }
                } catch (IOException e) {
                    System.out.println("Connection error: " + e.getMessage());
                    System.out.println("Reconnecting to server...");
                    
                    // Reconnect to server
                    connectToServer();
                    serverPrompt = in.readLine(); // Read LOGIN prompt again
                    if (!"LOGIN".equals(serverPrompt)) return false;
                }
                continue; // Go back to login options
            } else {
                System.out.println("Invalid option. Please enter 1, 2, 3, or 4.");
                continue;
            }
        }
        
        return false;
    }

    private String readCertificateFile(File certFile) throws IOException {
        // Read certificate as binary data and encode as Base64
        byte[] certBytes = Files.readAllBytes(certFile.toPath());
        return Base64.getEncoder().encodeToString(certBytes);
    }

    private void receiveMessages() {
        try {
            String message;
            while (connected && (message = in.readLine()) != null) {
                if (message.startsWith("MESSAGE ")) {
                    String content = message.substring(8);
                    System.out.println(content);
                } else if (message.startsWith("ROOM_JOINED ")) {
                    currentRoom = message.substring(12);
                    System.out.println("You joined room: " + currentRoom);
                } else if (message.equals("ROOM_LEFT")) {
                    System.out.println("You left the room.");
                    currentRoom = null;
                } else if (message.startsWith("HISTORY ")) {
                    System.out.println(message.substring(8));
                } else if (message.startsWith("ROOM_LIST_START")) {
                    System.out.println("Available rooms:");
                    while (!(message = in.readLine()).equals("ROOM_LIST_END")) {
                        System.out.println("- " + message);
                    }
                } else if (message.equals("ROOM_NOT_FOUND")) {
                    System.out.println("Room not found. Try creating it first.");
                } else if (message.equals("ROOM_EXISTS")) {
                    System.out.println("Room already exists. Try joining it instead.");
                } else if (message.startsWith("ROOM_CREATED ")) {
                    String roomName = message.substring(13);
                    System.out.println("Room created: " + roomName);
                }
            }
            
            // Se saímos do loop porque in.readLine() retornou null (conexão fechada normalmente)
            // mas ainda estamos "connected", tentar reconectar
            if (connected) {
                System.out.println("Server closed the connection gracefully. Attempting to reconnect...");
                connected = false;
                // Tentar reconectar apenas se ainda temos um token de sessão
                if (sessionToken != null) {
                    startReconnectionThread();
                }
            }
            
        } catch (IOException e) {
            // Reconectar apenas se não foi um logout explícito
            if (connected) {
                System.err.println("Connection to server lost unexpectedly: " + e.getMessage());
                System.err.println("Attempting to reconnect...");
                connected = false;
                
                // Iniciar thread de reconexão apenas se não foi um logout explícito e temos um token
                if (sessionToken != null) {
                    startReconnectionThread();
                }
            } else {
                System.out.println("Connection closed by client.");
            }
        }
    }
    
    private void startReconnectionThread() {
        Thread reconnectThread = new Thread(() -> {
            boolean reconnected = false;
            int attempts = 0;
            final int maxAttempts = 5;
            
            while (!reconnected && attempts < maxAttempts) {
                try {
                    attempts++;
                    System.out.println("Reconnection attempt " + attempts + " of " + maxAttempts + "...");
                    Thread.sleep(3000); // Esperar 3 segundos entre tentativas
                    
                    // Reconectar ao servidor
                    connectToServer();
                    
                    // Autenticar usando o token armazenado
                    if (authenticateReconnection()) {
                        // Iniciar uma nova thread de recepção
                        Thread receiverThread = new Thread(this::receiveMessages);
                        receiverThread.start();
                        
                        System.out.println("Reconnected to server successfully!");
                        
                        // Pequena pausa para garantir que mensagens de reconexão sejam exibidas
                        try {
                            Thread.sleep(1000);
                        } catch (InterruptedException e) {
                            // Ignorar interrupção
                        }
                        
                        // Exibir os comandos de ajuda após a reconexão bem-sucedida
                        System.out.println("\n"); // Linha em branco para separar melhor
                        displayHelp();
                        
                        reconnected = true;
                    } else {
                        System.out.println("Authentication failed during reconnection.");
                        socket.close();
                    }
                } catch (Exception e) {
                    System.err.println("Reconnection attempt failed: " + e.getMessage());
                }
            }
            
            if (!reconnected) {
                System.out.println("Could not reconnect after " + maxAttempts + " attempts.");
                System.out.println("Please restart the client and login again.");
                
                // Limpar sessão local se não conseguirmos reconectar
                sessionToken = null;
                currentUser = null;
                connected = false;
            }
        });
        
        reconnectThread.setDaemon(true);
        reconnectThread.start();
    }
    
    private boolean authenticateReconnection() throws IOException {
        String serverPrompt = in.readLine(); // Esperar "LOGIN"
        if (!"LOGIN".equals(serverPrompt)) return false;
        
        // Tentativa de autenticação com o token existente
        if (sessionToken != null && currentUser != null) {
            System.out.println("Attempting to reconnect as " + currentUser + "...");
            out.println("TOKEN");
            out.println(sessionToken);
            
            String response = in.readLine();
            if ("AUTH_SUCCESS".equals(response)) {
                System.out.println("Session restored successfully!");
                connected = true;
                
                // Quando reconecta com token, o servidor pode nos colocar em uma sala anterior
                // Vamos aguardar até 1 segundo por uma possível mensagem ROOM_JOINED
                try {
                    socket.setSoTimeout(1000); // Timeout de 1 segundo
                    String roomMessage = in.readLine();
                    if (roomMessage != null && roomMessage.startsWith("ROOM_JOINED ")) {
                        currentRoom = roomMessage.substring(12);
                       
                        System.out.println("Reconnected to room: " + currentRoom);
                       
                        
                        // Ler possíveis mensagens de histórico
                        while (true) {
                            socket.setSoTimeout(500); // Timeout menor para mensagens subsequentes
                            try {
                                String historyMessage = in.readLine();
                                if (historyMessage != null && historyMessage.startsWith("HISTORY ")) {
                                    System.out.println(historyMessage.substring(8));
                                } else {
                                    // Se não for mensagem de histórico, retornamos à leitura normal
                                    break;
                                }
                            } catch (Exception e) {
                                // Timeout, sem mais mensagens de história para ler
                                break;
                            }
                        }
                    }
                } catch (Exception e) {
                    // Timeout, não entramos em nenhuma sala
                    currentRoom = null;
                } finally {
                    socket.setSoTimeout(0); // Voltar para bloqueio infinito
                }
                
                return true;
            } else if ("USER_ALREADY_LOGGED_IN".equals(response)) {
                System.out.println("User is already logged in with another session.");
                return false;
            } else {
                System.out.println("Session token is no longer valid.");
                // Limpar token inválido
                sessionToken = null;
                currentUser = null;
                return false;
            }
        }
        
        return false;
    }

    private void displayHelp() {
        System.out.println("Available commands:");
        System.out.println("  help - Display this help message");
        System.out.println("  rooms - List available chat rooms");
        System.out.println("  join <room> - Join a chat room");
        System.out.println("  create <room> - Create a new chat room");
        System.out.println("  create-ai <room> <prompt> - Create a new AI chat room with a prompt");
        System.out.println("  leave - Leave the current room");
        System.out.println("  switch-user - Log out and log in with a different user");
        System.out.println("  exit - Exit the chat client");
        System.out.println("When in a room, just type your message to send it.");
        System.out.println("=================================================");
    }

    private void close() {
        connected = false;
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            System.err.println("Error closing connection: " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        String serverAddress = "localhost";
        int serverPort = 8080;
        boolean useSSL = false;
        
        for (int i = 0; i < args.length; i++) {
            if (i == 0 && !args[i].startsWith("-")) {
                serverAddress = args[i];
            } else if (i == 1 && !args[i].startsWith("-")) {
                try {
                    serverPort = Integer.parseInt(args[i]);
                } catch (NumberFormatException e) {
                    System.err.println("Invalid port number. Using default port 8080.");
                }
            } else if (args[i].equals("-ssl")) {
                useSSL = true;
            }
        }
        
        ChatClient client = new ChatClient(serverAddress, serverPort, useSSL);
        client.start();
    }
} 