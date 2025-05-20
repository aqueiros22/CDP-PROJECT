# Enhanced Secure Chat Application

This chat application provides a secure way for users to communicate in real-time through various chat rooms. It features persistent user sessions, SSL encryption, and multiple authentication methods.

## Features

- **User Registration and Authentication**
  - Username/password authentication
  - Session token persistence
  - Certificate-based authentication
  - SHA-256 password hashing

- **Secure Communication**
  - SSL/TLS encrypted connections
  - Session management with token-based authentication

- **Chat Functionality**
  - Multiple chat rooms
  - AI-assisted chat rooms
  - Message history
  - Room persistence across reconnections

## Running the Application

### Server

Start the server with optional SSL support:

```
java server.ChatServer [port] [-ssl]
```

Example:
```
java server.ChatServer 8080 -ssl
```

### Client

Start the client:

```
java client.ChatClient [server_address] [port] [-ssl]
```

Example:
```
java client.ChatClient localhost 8080 -ssl
```

## Setting Up SSL

For SSL to work properly, you need to create a server keystore and a client truststore.

### Creating a Server Keystore



## Client Authentication with Certificates

To use certificate-based authentication:

1. Create a client certificate:
```
keytool -genkeypair -alias [username] -keyalg RSA -keysize 2048 -validity 365 -keystore [username].p12 -storetype PKCS12 -storepass password
```

2. Export the certificate:
```
keytool -exportcert -alias [username] -file [username].cert -keystore [username].p12 -storetype PKCS12 -storepass password
```

3. Place the `.cert` file in the `.certs` directory of the client application.

4. Associate the certificate with the user 

```
java -cp bin server.CertificateRegistration [user] .certs\Antonio.cert
```

## Commands

Once connected:
- `help` - Display available commands
- `rooms` - List available chat rooms
- `join <room>` - Join a chat room
- `create <room>` - Create a new chat room
- `create-ai <room> <prompt>` - Create a new AI chat room with a prompt
- `leave` - Leave the current room
- `switch-user` - Log out and log in with a different user
- `exit` - Exit the chat client

## User Sessions

The application maintains user sessions across disconnections. If a user gets disconnected, they can reconnect with their token and will automatically be placed back in their previous room.

## Security Considerations

- Passwords are hashed with SHA-256 before storage
- SSL provides encrypted communication
- Multiple authentication methods provide flexibility and security
- Users can have different authenticated sessions in different terminals 