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
public class ChatClient {
    private final String serverAddress;
    private final int serverPort;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private boolean connected;
    private String sessionToken = null;
    private String currentRoom;
    private static final String TOKEN_FILE = ".session_token";

    public ChatClient(String serverAddress, int serverPort) {
        this.serverAddress = serverAddress;
        this.serverPort = serverPort;
        this.connected = false;
        this.currentRoom = null;
        this.sessionToken = loadTokenFromFile();
    }

    public void start() {
        try {
            // Connect to server
            socket = new Socket(serverAddress, serverPort);
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            connected = true;

            // Handle user authentication first
            if (!authenticate()) {
                System.out.println("Authentication failed. Exiting...");
                close();
                return;
            }

            // Start message receiver thread AFTER authentication
            Thread receiverThread = new Thread(this::receiveMessages);
            receiverThread.start();

            // Main command loop
            Scanner scanner = new Scanner(System.in);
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
    private String loadTokenFromFile() {
        try (BufferedReader reader = new BufferedReader(new FileReader(TOKEN_FILE))) {
            return reader.readLine();
        } catch (IOException e) {
            return null;
        }
    }

    private void saveTokenToFile(String token) {
        try (PrintWriter writer = new PrintWriter(new FileWriter(TOKEN_FILE))) {
            writer.println(token);
        } catch (IOException e) {
            // Ignore
        }
    }

   private boolean authenticate() throws IOException {
        String serverPrompt = in.readLine(); // Espera "LOGIN"
        if (!"LOGIN".equals(serverPrompt)) return false;
        if (sessionToken != null) {
            out.println("TOKEN");
            out.println(sessionToken);
            String result = in.readLine();
            return "AUTH_SUCCESS".equals(result);
        } else {
            out.println("USERNAME");
            String line = in.readLine();
            if (!"USERNAME".equals(line)) return false;
            Scanner scanner = new Scanner(System.in);
            System.out.print("Username: ");
            String username = scanner.nextLine();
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
                    saveTokenToFile(sessionToken);
                }
                return true;
            }
            return false;
        }
    }

    private void receiveMessages() {
        try {
            String message;
            while (connected && (message = in.readLine()) != null) {
                if (message.startsWith("ROOM_LIST_START")) {
                    System.out.println("Available rooms:");
                    while (!(message = in.readLine()).equals("ROOM_LIST_END")) {
                        System.out.println("- " + message);
                    }
                } else if (message.startsWith("ROOM_JOINED ")) {
                    currentRoom = message.substring(12);
                    System.out.println("You joined room: " + currentRoom);
                } else if (message.startsWith("ROOM_CREATED ")) {
                    String roomName = message.substring(13);
                    System.out.println("Room created: " + roomName);
                } else if (message.startsWith("HISTORY ")) {
                    System.out.println(message.substring(8));
                } else if (message.startsWith("MESSAGE ")) {
                    System.out.println(message.substring(8));
                } else if (message.equals("ROOM_NOT_FOUND")) {
                    System.out.println("Room not found. Try creating it first.");
                } else if (message.equals("ROOM_EXISTS")) {
                    System.out.println("Room already exists. Try joining it instead.");
                }
            }
        } catch (IOException e) {
            if (connected) {
                System.err.println("Connection to server lost: " + e.getMessage());
                connected = false;
            }
        }
    }

    private void displayHelp() {
        System.out.println("Available commands:");
        System.out.println("  help - Display this help message");
        System.out.println("  rooms - List available chat rooms");
        System.out.println("  join <room> - Join a chat room");
        System.out.println("  create <room> - Create a new chat room");
        System.out.println("  create-ai <room> <prompt> - Create a new AI chat room with a prompt");
        System.out.println("  leave - Leave the current room");
        System.out.println("  exit - Exit the chat client");
        System.out.println("When in a room, just type your message to send it.");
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
        
        if (args.length >= 1) {
            serverAddress = args[0];
        }
        
        if (args.length >= 2) {
            try {
                serverPort = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port number. Using default port 8080.");
            }
        }
        
        ChatClient client = new ChatClient(serverAddress, serverPort);
        client.start();
    }
} 