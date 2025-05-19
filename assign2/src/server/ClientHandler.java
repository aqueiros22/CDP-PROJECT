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
    private final SessionManager sessionManager;
    private PrintWriter out;
    private BufferedReader in;
    private User currentUser;
    private ChatRoom currentRoom;
    private String sessionToken;

    public ClientHandler(Socket socket, UserManager userManager, RoomManager roomManager, SessionManager sessionManager) {
        this.clientSocket = socket;
        this.userManager = userManager;
        this.roomManager = roomManager;
        this.sessionManager = sessionManager;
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
            leaveCurrentRoom(false);
            closeConnection();
        }
    }

    private boolean authenticate() throws IOException {
        out.println("LOGIN");
        out.flush();
        String line = in.readLine();
        if ("TOKEN".equals(line)) {
            String token = in.readLine();
            User user = sessionManager.getUserByToken(token);
            if (user != null) {
                this.currentUser = user;
                this.sessionToken = token;
                String lastRoom = sessionManager.getLastRoom(token);
                out.println("AUTH_SUCCESS");
                if (lastRoom != null) {
                    ChatRoom room = roomManager.getRoom(lastRoom);
                    if (room != null) {
                        room.addUser(currentUser, this);
                        currentRoom = room;
                        out.println("REJOINED_ROOM " + lastRoom);
                        for (String message : room.getHistory()) {
                            out.println("HISTORY " + message);
                        }
                    }
                }
                return true;
            } else {
                out.println("AUTH_FAILED");
                return false;
            }
        } else if ("USERNAME".equals(line)) {
            out.println("USERNAME");
            out.flush();
            String username = in.readLine();
            out.println("PASSWORD");
            String password = in.readLine();
            User user = userManager.authenticate(username, password);
            if (user != null) {
                this.currentUser = user;
                String token = sessionManager.createSession(user);
                out.println("AUTH_SUCCESS");
                out.println("TOKEN " + token);
                this.sessionToken = token;
                return true;
            } else {
                out.println("AUTH_FAILED");
                return false;
            }
        }
        out.println("AUTH_FAILED");
        return false;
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
                leaveCurrentRoom(true);
                break;
            case "LOGOUT":
                leaveCurrentRoom(true);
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
        leaveCurrentRoom(true);
        ChatRoom room = roomManager.getRoom(roomName);
        if (room == null) {
            out.println("ROOM_NOT_FOUND");
            return;
        }
        room.addUser(currentUser, this);
        currentRoom = room;
        // Atualize o SessionManager com a sala atual
        if (sessionToken != null) {
            sessionManager.setLastRoom(sessionToken, roomName);
        }
        out.println("ROOM_JOINED " + roomName);
        for (String message : room.getHistory()) {
            out.println("HISTORY " + message);
        }
        room.broadcastMessage("[" + currentUser.getUsername() + " enters the room]");
    }

    private void leaveCurrentRoom(boolean explicit) {
        if (currentRoom != null && currentUser != null) {
            currentRoom.removeUser(currentUser);
            currentRoom.broadcastMessage("[" + currentUser.getUsername() + " leaves the room]");
            if (explicit && sessionToken != null) {
                sessionManager.setLastRoom(sessionToken, null);
            }
            currentRoom = null;
        }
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