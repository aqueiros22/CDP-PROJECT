package client;

import java.io.*;
import java.net.*;

public class TestClient {
    public static void main(String[] args) throws IOException {
        Socket socket = new Socket("localhost", 8080);
        System.out.println("Connected to server");
        
        PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        
        String message = in.readLine();
        System.out.println("Received: " + message);
        
        out.println("RESPONSE");
        System.out.println("Sent RESPONSE");
        
        socket.close();
    }
} 