package server;

public class AIChatRoom extends ChatRoom {
    private final String prompt;
    private final LLMConnector llmConnector;

    public AIChatRoom(String name, String prompt) {
        super(name);
        this.prompt = prompt;
        this.llmConnector = new LLMConnector();
    }

    @Override
    public void broadcastMessage(String message) {
        roomLock.writeLock().lock();
        try {
            messageHistory.add(message);
            
            // Broadcast to all users in the room
            for (ClientHandlerInterface handler : users.values()) {
                handler.sendDirectMessage(message);
            }
            
            // If the message is from a user (not system or bot), generate AI response
            if (message.contains(": ") && !message.startsWith("[") && !message.startsWith("Bot: ")) {
                generateAIResponse();
            }
        } finally {
            roomLock.writeLock().unlock();
        }
    }

    private void generateAIResponse() {
        // Prepare context for the AI
        StringBuilder context = new StringBuilder();
        context.append(prompt).append("\n\n");
        
        // Add message history
        for (String msg : messageHistory) {
            context.append(msg).append("\n");
        }
        
        // Get response from LLM
        String aiResponse = llmConnector.getResponse(context.toString());
        
        // Broadcast the AI response
        String botMessage = "Bot: " + aiResponse;
        messageHistory.add(botMessage);
        
        // Send to all users
        for (ClientHandlerInterface handler : users.values()) {
            handler.sendDirectMessage(botMessage);
        }
    }
} 