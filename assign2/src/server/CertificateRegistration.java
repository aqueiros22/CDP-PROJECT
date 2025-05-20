package server;

import java.io.*;
import java.util.Base64;
import java.nio.file.Files;
import java.nio.file.Paths;

public class CertificateRegistration {
    public static void main(String[] args) {
        if (args.length != 2) {
            System.out.println("Usage: java -cp bin server.CertificateRegistration <username> <certificateFile>");
            return;
        }
        
        String username = args[0];
        String certFile = args[1];
        
        try {
            // Read certificate as binary data and encode as Base64
            byte[] certBytes = Files.readAllBytes(Paths.get(certFile));
            String certBase64 = Base64.getEncoder().encodeToString(certBytes);
            
            System.out.println("Read certificate from file: " + certFile);
            System.out.println("Certificate size in bytes: " + certBytes.length);
            System.out.println("Base64 content length: " + certBase64.length());
            System.out.println("First 20 chars of Base64: " + 
                (certBase64.length() > 20 ? certBase64.substring(0, 20) : certBase64));
            
            // Get UserManager and load users
            UserManager userManager = new UserManager();
            User user = userManager.getUser(username);
            
            if (user == null) {
                System.out.println("User not found: " + username);
                System.out.println("Available users: " + String.join(", ", userManager.getAllUsernames()));
                return;
            }
            
            // Set certificate and save
            user.setCertificate(certBase64);
            System.out.println("Certificate registered for user: " + username);
            
            // Force save
            boolean success = userManager.updateUser(user);
            if (success) {
                System.out.println("User data saved successfully.");
            } else {
                System.out.println("Failed to save user data.");
            }
            
        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
        }
    }
} 