package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

public class ClientHandler implements ClientHandlerInterface {
    private final Socket clientSocket;
    private final UserManager userManager;
    private final RoomManager roomManager;
    private PrintWriter out;
    private BufferedReader in;
    private User currentUser;
    private ChatRoom currentRoom;

    public ClientHandler(Socket socket, UserManager userManager, RoomManager roomManager) {
        this.clientSocket = socket;
        this.userManager = userManager;
        this.roomManager = roomManager;
        this.currentUser = null;
        this.currentRoom = null;
    }

    public void handle() {
        try {
            // Initialize input and output streams
            out = new PrintWriter(clientSocket.getOutputStream(), true);  // true enables auto-flush
            in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));

            // Authentication phase
            if (!authenticate()) {
                closeConnection();
                return;
            }

            // Main command loop
            String inputLine;
            while ((inputLine = in.readLine()) != null) {
                processCommand(inputLine);
            }
        } catch (IOException e) {
            System.err.println("Error handling client: " + e.getMessage());
        } finally {
            leaveCurrentRoom();
            closeConnection();
        }
    }

    private boolean authenticate() throws IOException {
        System.out.println("DEBUG: Sending LOGIN prompt");
        out.println("LOGIN");
        out.flush();  // Explicitly flush the output
        
        // Read username
        System.out.println("DEBUG: Sending USERNAME prompt");
        out.println("USERNAME");
        out.flush();  // Explicitly flush the output
        System.out.println("DEBUG: Waiting for username");
        String username = in.readLine();
        System.out.println("DEBUG: Received username: " + username);
        
        // Read password
        out.println("PASSWORD");
        String password = in.readLine();
        
        // Authenticate user
        User user = userManager.authenticate(username, password);
        if (user != null) {
            this.currentUser = user;
            out.println("AUTH_SUCCESS");
            return true;
        } else {
            out.println("AUTH_FAILED");
            return false;
        }
    }

    private void processCommand(String command) throws IOException {
        String[] parts = command.split(" ", 2);
        String cmd = parts[0].toUpperCase();
        
        switch (cmd) {
            case "LIST_ROOMS":
                listRooms();
                break;
            case "JOIN_ROOM":
                if (parts.length > 1) {
                    joinRoom(parts[1]);
                }
                break;
            case "CREATE_ROOM":
                if (parts.length > 1) {
                    createRoom(parts[1], false, null);
                }
                break;
            case "CREATE_AI_ROOM":
                if (parts.length > 1) {
                    String[] roomInfo = parts[1].split(":", 2);
                    if (roomInfo.length == 2) {
                        createRoom(roomInfo[0], true, roomInfo[1]);
                    }
                }
                break;
            case "SEND_MESSAGE":
                if (parts.length > 1 && currentRoom != null) {
                    sendMessage(parts[1]);
                }
                break;
            case "LEAVE_ROOM":
                leaveCurrentRoom();
                break;
            case "LOGOUT":
                leaveCurrentRoom();
                closeConnection();
                break;
            default:
                out.println("UNKNOWN_COMMAND");
        }
    }

    private void listRooms() {
        out.println("ROOM_LIST_START");
        for (String roomName : roomManager.getRoomNames()) {
            out.println(roomName);
        }
        out.println("ROOM_LIST_END");
    }

    private void joinRoom(String roomName) {
        // Leave current room if in one
        leaveCurrentRoom();
        
        // Try to join the requested room
        ChatRoom room = roomManager.getRoom(roomName);
        if (room == null) {
            out.println("ROOM_NOT_FOUND");
            return;
        }
        
        // Add user to room
        room.addUser(currentUser, this);
        currentRoom = room;
        
        // Send room history
        out.println("ROOM_JOINED " + roomName);
        for (String message : room.getHistory()) {
            out.println("HISTORY " + message);
        }
        
        // Announce user entry
        room.broadcastMessage("[" + currentUser.getUsername() + " enters the room]");
    }

    private void createRoom(String roomName, boolean isAI, String prompt) {
        if (roomManager.roomExists(roomName)) {
            out.println("ROOM_EXISTS");
            return;
        }
        
        ChatRoom newRoom;
        if (isAI) {
            newRoom = new AIChatRoom(roomName, prompt);
        } else {
            newRoom = new ChatRoom(roomName);
        }
        
        roomManager.addRoom(newRoom);
        out.println("ROOM_CREATED " + roomName);
        
        // Join the newly created room
        joinRoom(roomName);
    }

    private void sendMessage(String message) {
        if (currentRoom != null) {
            currentRoom.broadcastMessage(currentUser.getUsername() + ": " + message);
        }
    }

    private void leaveCurrentRoom() {
        if (currentRoom != null && currentUser != null) {
            currentRoom.removeUser(currentUser);
            currentRoom.broadcastMessage("[" + currentUser.getUsername() + " leaves the room]");
            currentRoom = null;
        }
    }

    public void sendDirectMessage(String message) {
        out.println("MESSAGE " + message);
    }

    private void closeConnection() {
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (clientSocket != null) clientSocket.close();
        } catch (IOException e) {
            System.err.println("Error closing connection: " + e.getMessage());
        }
    }
} 