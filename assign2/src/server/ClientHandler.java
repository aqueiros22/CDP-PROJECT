package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;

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
    private boolean isNormalDisconnect = false;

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
                isNormalDisconnect = true;
                closeConnection();
                return;
            }

            // Main command loop
            String inputLine;
            while ((inputLine = in.readLine()) != null) {
                processCommand(inputLine);
            }
            
            isNormalDisconnect = true;
            
        } catch (SocketTimeoutException e) {
            System.err.println("Client timed out: " + e.getMessage());
            isNormalDisconnect = false;
        } catch (IOException e) {
            System.err.println("Client disconnected unexpectedly: " + e.getMessage());
            // This is where Ctrl+C and other abrupt disconnections are caught
            isNormalDisconnect = false;
            // Ensure the session is kept for reconnection
            System.out.println("Abrupt connection termination detected. Session will be preserved for reconnection.");
        } catch (Exception e) {
            System.err.println("Error handling client: " + e.getMessage());
            isNormalDisconnect = false;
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
            
            // Check if the token is valid
            User user = sessionManager.getUserByToken(token);
            if (user != null) {
                this.currentUser = user;
                this.sessionToken = token;
                
                // Se o login for com token, entrar na sala anterior
                String lastRoom = sessionManager.getLastRoom(token);
                out.println("AUTH_SUCCESS");
                if (lastRoom != null) {
                    joinRoom(lastRoom, true);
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
            
            // Check if user is already logged in
            if (sessionManager.isUserActive(username)) {
                out.println("USER_ALREADY_LOGGED_IN");
                out.println("already log in, please log out first and try again");
                return false;
            }
            
            User user = userManager.authenticate(username, password);
            if (user != null) {
                this.currentUser = user;
                String token = sessionManager.createSession(user);
                
                out.println("AUTH_SUCCESS");
                out.println("TOKEN " + token);
                this.sessionToken = token;
                
                // Não entrar automaticamente em sala quando login for por username/password
                // String lastRoom = sessionManager.getLastRoom(token);
                // if (lastRoom != null) {
                //     joinRoom(lastRoom, true);
                // }
                
                return true;
            } else {
                out.println("AUTH_FAILED");
                return false;
            }
        } else if ("REGISTER".equals(line)) {
            out.println("USERNAME");
            out.flush();
            String username = in.readLine();
            out.println("PASSWORD");
            String password = in.readLine();
            
            // Check if user is already logged in
            if (sessionManager.isUserActive(username)) {
                out.println("USER_ALREADY_LOGGED_IN");
                out.println("already log in, please log out first and try again");
                return false;
            }
            
            boolean registered = userManager.registerUser(username, password);
            if (registered) {
                out.println("REGISTER_SUCCESS");
                User user = userManager.authenticate(username, password);
                if (user != null) {
                    this.currentUser = user;
                    String token = sessionManager.createSession(user);
                    
                    out.println("AUTH_SUCCESS");
                    out.println("TOKEN " + token);
                    this.sessionToken = token;
                    
                    // Não entrar automaticamente em sala quando o login for por registro
                    
                    return true;
                }
                return false;
            } else {
                out.println("REGISTER_FAILED");
                return false;
            }
        } else if ("CERTIFICATE".equals(line)) {
            String certificate = in.readLine();
            // Validate certificate and find matching user
            // This is a simplified implementation - in a real system, you would validate
            // against a certificate authority and use proper X.509 certificates
            
            System.out.println("Received certificate, length: " + certificate.length());
            if (certificate.length() > 20) {
                System.out.println("First 20 chars: " + certificate.substring(0, 20));
            }
            
            // TODO: Implement proper certificate validation
            User certUser = findUserByCertificate(certificate);
            if (certUser != null) {
                // Check if user is already logged in
                if (sessionManager.isUserActive(certUser.getUsername())) {
                    out.println("USER_ALREADY_LOGGED_IN");
                    out.println("already log in, please log out first and try again");
                    return false;
                }
                
                this.currentUser = certUser;
                String token = sessionManager.createSession(certUser);
                
                out.println("AUTH_SUCCESS");
                out.println("TOKEN " + token);
                this.sessionToken = token;
                
                // Não entrar automaticamente em sala quando o login for por certificado
                // String lastRoom = sessionManager.getLastRoom(token);
                // if (lastRoom != null) {
                //     joinRoom(lastRoom, true);
                // }
                
                return true;
            } else {
                out.println("AUTH_FAILED");
                return false;
            }
        }
        
        out.println("AUTH_FAILED");
        return false;
    }
    
    private User findUserByCertificate(String certificate) {
        // In a real implementation, this would validate the certificate
        // against a certificate authority and extract the user information
        
        System.out.println("Looking for certificate match...");
        System.out.println("Certificate length: " + certificate.length());
        
        // Try to decode if the certificate is Base64 encoded
        String certToCompare = certificate;
        
        // Output first part of certificate for debugging
        if (certificate.length() > 20) {
            System.out.println("First 20 chars of received cert: " + certificate.substring(0, 20));
        }
        
        for (String username : userManager.getAllUsernames()) {
            User user = userManager.getUser(username);
            System.out.println("Checking user: " + username);
            if (user != null && user.hasCertificate()) {
                String storedCert = user.getCertificate();
                System.out.println("  User has certificate, length: " + storedCert.length());
                
                // Output first part of stored certificate for debugging
                if (storedCert.length() > 20) {
                    System.out.println("  First 20 chars of stored cert: " + storedCert.substring(0, 20));
                }
                
                // Exact comparison
                if (storedCert.equals(certToCompare)) {
                    System.out.println("  Certificate match found!");
                    return user;
                }
                
                // Try trimming in case of whitespace issues
                if (storedCert.trim().equals(certToCompare.trim())) {
                    System.out.println("  Certificate match found after trimming!");
                    return user;
                }
                
                System.out.println("  No exact match for user: " + username);
            }
        }
        System.out.println("No certificate match found for any user.");
        return null;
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
                    joinRoom(parts[1], false);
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
                isNormalDisconnect = true;
                if (sessionToken != null) {
                    sessionManager.endSession(sessionToken);
                    sessionToken = null;
                }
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
        joinRoom(roomName, false);
    }
    
    private void joinRoom(String roomName, boolean isReconnection) {
        leaveCurrentRoom(true);
        ChatRoom room = roomManager.getRoom(roomName);
        if (room == null) {
            out.println("ROOM_NOT_FOUND");
            return;
        }
        room.addUser(currentUser, this);
        currentRoom = room;
        // Update SessionManager with current room
        if (sessionToken != null) {
            sessionManager.setLastRoom(sessionToken, roomName);
        }
        out.println("ROOM_JOINED " + roomName);
        for (String message : room.getHistory()) {
            out.println("HISTORY " + message);
        }
        if (!isReconnection) {
            room.broadcastMessage("[" + currentUser.getUsername() + " enters the room]");
        } else {
                      
            room.broadcastMessage("[" + currentUser.getUsername() + " reconnected to the room]");
        
        }
    }

    private void leaveCurrentRoom(boolean explicit) {
        if (currentRoom != null && currentUser != null) {
            currentRoom.removeUser(currentUser);
            
            // Only broadcast a leave message if this is an explicit leave action
            // or a normal disconnect, not an abrupt disconnect
            if (explicit || isNormalDisconnect) {
                currentRoom.broadcastMessage("[" + currentUser.getUsername() + " leaves the room]");
            } else {
                // For abrupt disconnections, use a different message
                currentRoom.broadcastMessage("[" + currentUser.getUsername() + " disconnected unexpectedly]");
            }
            
            if (explicit) {
                // Only clear the room association if explicit logout or room change
                if (sessionToken != null) {
                    sessionManager.setLastRoom(sessionToken, null);
                }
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
            // Se ainda temos um token de sessão, terminar a sessão apenas se for uma desconexão normal
            if (sessionToken != null) {
                if (isNormalDisconnect) {
                    System.out.println("Normal disconnect - Ending session for: " + 
                        (currentUser != null ? currentUser.getUsername() : "unknown user"));
                    sessionManager.endSession(sessionToken);
                    sessionToken = null;
                    currentUser = null;
                } else {
                    System.out.println("Unexpected disconnect - Preserving session for: " + 
                        (currentUser != null ? currentUser.getUsername() : "unknown user") + 
                        " to allow reconnection");
                    // Não fazer nada com o token para permitir reconexão
                    if (sessionToken != null) {
                        System.out.println("Session token preserved: " + sessionToken.substring(0, 8) + "...");
                        // Set a longer expiry time for the session to allow for reconnection
                        sessionManager.extendSessionExpiry(sessionToken);
                    }
                }
            }
            
            if (out != null) out.close();
            if (in != null) in.close();
            if (clientSocket != null && !clientSocket.isClosed()) clientSocket.close();
        } catch (IOException e) {
            System.err.println("Error closing connection: " + e.getMessage());
        }
    }
} 