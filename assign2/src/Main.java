public class Main {
    public static void main(String[] args) {
        System.out.println("Java Secure TCP Chat System");
        System.out.println("---------------------------");
        System.out.println("To start the server: java server.ChatServer [port] [-ssl]");
        System.out.println("To start a client: java client.ChatClient [server_address] [port] [-ssl]");
        System.out.println("\nAuthentication Options:");
        System.out.println("1. Username/Password");
        System.out.println("2. Session Token (automatic after first login)");
        System.out.println("3. User Registration");
        System.out.println("4. Certificate-based Authentication");
        System.out.println("\nSecurity Features:");
        System.out.println("- SSL/TLS encrypted connections");
        System.out.println("- SHA-256 password hashing");
        System.out.println("- Token-based session management");
        System.out.println("- User reconnection and room persistence");
        System.out.println("\nSee README.md for detailed instructions on setting up SSL and certificates.");
    }
} 