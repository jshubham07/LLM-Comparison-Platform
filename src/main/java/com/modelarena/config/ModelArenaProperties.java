package com.modelarena.config;

import java.time.Duration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "model-arena")
public class ModelArenaProperties {
    private Duration requestTimeout = Duration.ofMinutes(3);
    private final Gemini gemini = new Gemini();
    private final Groq groq = new Groq();
    private final Ollama ollama = new Ollama();

    @Getter
    @Setter
    public static class Gemini {
        private String apiKey = "";
        private String model = "gemini-3.1-flash-lite";
    }

    @Getter
    @Setter
    public static class Groq {
        private boolean enabled;
        private String apiKey = "";
        private String baseUrl = "https://api.groq.com/openai/v1";
        private String modelOne = "openai/gpt-oss-120b";
        private String modelTwo = "qwen/qwen3.8-27b";
    }

    @Getter
    @Setter
    public static class Ollama {
        private boolean enabled = true;
        private String baseUrl = "http://localhost:11434";
        private String model = "deepseek-r1:1.5b";
    }
}
