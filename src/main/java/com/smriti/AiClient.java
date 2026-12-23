package com.smriti;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.util.*;

@Component
public class AiClient {
    private final RestClient http;
    private final String chatModel, embedModel;

    public AiClient(@Value("${ai.key}") String key, @Value("${ai.chat-model}") String chatModel,
                    @Value("${ai.embed-model}") String embedModel) {
        this.chatModel = chatModel;
        this.embedModel = embedModel;
        this.http = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com/v1beta/openai")
                .defaultHeader("Authorization", "Bearer " + key)
                .build();
    }

    public List<double[]> embed(List<String> texts) {
        JsonNode res = http.post().uri("/embeddings")
                .body(Map.of("model", embedModel, "input", texts))
                .retrieve().body(JsonNode.class);
        List<double[]> out = new ArrayList<>();
        for (JsonNode item : res.get("data")) {
            JsonNode v = item.get("embedding");
            double[] d = new double[v.size()];
            for (int i = 0; i < d.length; i++) d[i] = v.get(i).asDouble();
            out.add(d);
        }
        return out;
    }

    public String chat(String system, String user) {
        JsonNode res = http.post().uri("/chat/completions")
                .body(Map.of("model", chatModel, "messages", List.of(
                        Map.of("role", "system", "content", system),
                        Map.of("role", "user", "content", user))))
                .retrieve().body(JsonNode.class);
        return res.at("/choices/0/message/content").asText();
    }
}
