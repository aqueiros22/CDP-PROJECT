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
                "{\"model\": \"llama2\", \"prompt\": \"%s\", \"stream\": false}",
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

            // Parse JSON response (simplified)
            String jsonResponse = response.toString();
            // Extract the response text from the JSON
            // In a real implementation, use a proper JSON parser
            int startIndex = jsonResponse.indexOf("\"response\":\"") + 12;
            int endIndex = jsonResponse.indexOf("\"", startIndex);
            return jsonResponse.substring(startIndex, endIndex);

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