package server;

import java.io.*;
import java.net.*;

public class TestServer {
    public static void main(String[] args) throws IOException {
        ServerSocket serverSocket = new ServerSocket(8080);
        System.out.println("Test server started on port 8080");
        
        Socket clientSocket = serverSocket.accept();
        System.out.println("Client connected");
        
        PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true);
        BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
        
        out.println("TEST_MESSAGE");
        System.out.println("Sent TEST_MESSAGE");
        
        String response = in.readLine();
        System.out.println("Received: " + response);
        
        clientSocket.close();
        serverSocket.close();
    }
} 