package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class LLMConnector {
    private static final String OLLAMA_API_URL = "http://localhost:11434/api/generate";

    public String getResponse(String prompt) {
        try {
            URL url = new URL(OLLAMA_API_URL);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);

            // Create JSON request
            String jsonRequest = String.format(
                "{\"model\": \"llama3\", \"prompt\": \"%s\", \"stream\": false}",
                escapeJson(prompt)
            );

            // Send request
            try (OutputStream os = connection.getOutputStream()) {
                byte[] input = jsonRequest.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            // Read response
            StringBuilder response = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                String responseLine;
                while ((responseLine = br.readLine()) != null) {
                    response.append(responseLine.trim());
                }
            }

            String jsonResponse = response.toString();

            
            int startIndex = jsonResponse.indexOf("\"response\":\"") + 12;
            int endIndex = jsonResponse.indexOf("\",", startIndex); // tenta encontrar o fim do campo
            if (endIndex == -1) {
                endIndex = jsonResponse.lastIndexOf("\""); // fallback
            }
            String rawResponse = jsonResponse.substring(startIndex, endIndex);
            return rawResponse.replace("\\n", " ").replace("\\t", " ").replace("\\\"", " ").replace("\n", " ").replace("\r", " ");
            


        } catch (IOException e) {
            System.err.println("Error connecting to LLM: " + e.getMessage());
            return "Sorry, I'm having trouble thinking right now.";
        }
    }

    private String escapeJson(String input) {
        return input.replace("\\", "\\\\")
                   .replace("\"", "\\\"")
                   .replace("\n", "\\n")
                   .replace("\r", "\\r")
                   .replace("\t", "\\t");
    }
} 