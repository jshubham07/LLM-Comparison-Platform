package com.modelarena.config;

import java.util.ArrayList;
import java.util.List;

import com.google.genai.Client;
import com.modelarena.model.ModelAvailability;
import com.modelarena.model.ModelDefinition;
import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientAsync;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.client.okhttp.OpenAIOkHttpClientAsync;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
public class AiModelConfig {

    @Bean
    ModelRuntimeRegistry modelRuntimeRegistry(ModelArenaProperties properties) {
        List<ModelDefinition> models = new ArrayList<>(4);

        ModelArenaProperties.Gemini gemini = properties.getGemini();
        ModelAvailability geminiAvailability = StringUtils.hasText(gemini.getApiKey())
                ? ModelAvailability.CONFIGURED : ModelAvailability.NOT_CONFIGURED;
        ChatModel geminiClient = geminiAvailability == ModelAvailability.CONFIGURED
                ? GoogleGenAiChatModel.builder()
                    .genAiClient(Client.builder().apiKey(gemini.getApiKey()).build())
                    .options(GoogleGenAiChatOptions.builder().model(gemini.getModel()).build())
                    .build()
                : null;
        models.add(new ModelDefinition("gemini", "Gemini", "Google AI Studio", gemini.getModel(),
                geminiAvailability, geminiAvailability == ModelAvailability.CONFIGURED
                        ? "API key configured" : "Add GEMINI_API_KEY to enable this model", geminiClient));

        ModelArenaProperties.Groq groq = properties.getGroq();
        ModelAvailability groqAvailability = groqAvailability(groq);
        ChatModel gptOss = groqAvailability == ModelAvailability.CONFIGURED
                ? groqClient(groq, groq.getModelOne()) : null;
        ChatModel qwen = groqAvailability == ModelAvailability.CONFIGURED
                ? groqClient(groq, groq.getModelTwo()) : null;
        String groqMessage = switch (groqAvailability) {
            case CONFIGURED -> "Groq enabled · billing is controlled by your Groq account";
            case DISABLED -> "Groq is disabled. Set GROQ_ENABLED=true only after reviewing billing";
            case NOT_CONFIGURED -> "Add GROQ_API_KEY to enable Groq models";
        };
        models.add(new ModelDefinition("gpt-oss", "GPT-OSS 120B", "GroqCloud", groq.getModelOne(),
                groqAvailability, groqMessage, gptOss));
        models.add(new ModelDefinition("qwen", "Qwen 3.8 27B", "GroqCloud", groq.getModelTwo(),
                groqAvailability, groqMessage, qwen));

        ModelArenaProperties.Ollama ollama = properties.getOllama();
        ModelAvailability ollamaAvailability = !ollama.isEnabled() ? ModelAvailability.DISABLED
                : StringUtils.hasText(ollama.getBaseUrl()) && StringUtils.hasText(ollama.getModel())
                    ? ModelAvailability.CONFIGURED : ModelAvailability.NOT_CONFIGURED;
        ChatModel ollamaClient = ollamaAvailability == ModelAvailability.CONFIGURED
                ? OllamaChatModel.builder()
                    .ollamaApi(OllamaApi.builder().baseUrl(ollama.getBaseUrl()).build())
                    .options(OllamaChatOptions.builder().model(ollama.getModel()).build())
                    .build()
                : null;
        String ollamaMessage = switch (ollamaAvailability) {
            case CONFIGURED -> "Local endpoint configured · runtime health is checked when you run a prompt";
            case DISABLED -> "Ollama is disabled with OLLAMA_ENABLED=false";
            case NOT_CONFIGURED -> "Set OLLAMA_BASE_URL and OLLAMA_MODEL to enable the local model";
        };
        models.add(new ModelDefinition("deepseek", "DeepSeek R1", "Ollama · Local", ollama.getModel(),
                ollamaAvailability, ollamaMessage, ollamaClient));

        return new ModelRuntimeRegistry(List.copyOf(models), properties.getRequestTimeout());
    }

    private static ModelAvailability groqAvailability(ModelArenaProperties.Groq groq) {
        if (!groq.isEnabled()) return ModelAvailability.DISABLED;
        if (!StringUtils.hasText(groq.getApiKey())) return ModelAvailability.NOT_CONFIGURED;
        return ModelAvailability.CONFIGURED;
    }

    private static ChatModel groqClient(ModelArenaProperties.Groq groq, String model) {
        OpenAIClient sync = OpenAIOkHttpClient.builder()
                .apiKey(groq.getApiKey())
                .baseUrl(groq.getBaseUrl())
                .build();
        OpenAIClientAsync async = OpenAIOkHttpClientAsync.builder()
                .apiKey(groq.getApiKey())
                .baseUrl(groq.getBaseUrl())
                .build();
        return OpenAiChatModel.builder()
                .openAiClient(sync)
                .openAiClientAsync(async)
                .options(OpenAiChatOptions.builder().model(model).build())
                .build();
    }
}
