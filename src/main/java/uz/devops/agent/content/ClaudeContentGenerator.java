package uz.devops.agent.content;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import uz.devops.agent.config.AgentProperties;

/**
 * Claude Messages API ({@code POST /v1/messages}) orqali kontent generatsiyasi.
 * JSON buzilgan yoki validatsiyadan o'tmasa, xatolarni qo'shib bir marta qayta so'raydi.
 */
public class ClaudeContentGenerator implements ContentGenerator {

    private static final Logger log = LoggerFactory.getLogger(ClaudeContentGenerator.class);

    static final String BASE_URL = "https://api.anthropic.com";
    static final String API_VERSION = "2023-06-01";
    static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";
    /** Server tomonidagi refusal fallback'ini qo'llaydigan modellar. */
    private static final Set<String> FALLBACK_MODELS = Set.of(
            "claude-opus-5-5", "claude-opus-5", "claude-sonnet-5-5", "claude-fable-5-2", "claude-fable-5-1");

    private final RestClient http;
    private final AgentProperties.Anthropic config;
    private final ContentValidator validator;
    private final ObjectMapper mapper;
    private final String systemPrompt;
    private final String schema;

    public ClaudeContentGenerator(RestClient.Builder httpBuilder, AgentProperties.Anthropic config,
                                  ContentValidator validator, ObjectMapper mapper) {
        this.http = httpBuilder.baseUrl(BASE_URL).build();
        this.config = config;
        this.validator = validator;
        this.mapper = mapper;
        this.systemPrompt = readResource("prompts/system-uz.md");
        this.schema = readResource("prompts/content-schema.json");
    }

    @Override
    public ContentPackage generate(String topic) {
        if (config.apiKey() == null || config.apiKey().isBlank()) {
            throw new ContentGenerationException("ANTHROPIC_API_KEY berilmagan");
        }
        String request = userMessage(topic);
        Attempt first = attempt(request, topic);
        if (first.ok()) {
            return first.pkg();
        }
        log.warn("Birinchi javob yaroqsiz ({}), qayta so'ralmoqda", String.join("; ", first.errors()));

        Attempt second = attempt(retryMessage(request, first), topic);
        if (second.ok()) {
            return second.pkg();
        }
        throw new ContentGenerationException(
                "Claude javobi 2 urinishda ham yaroqsiz: " + String.join("; ", second.errors()));
    }

    String userMessage(String topic) {
        return "Mavzu: " + topic.strip() + "\n\n"
                + "JSON sxema (limitlar maydon qiymatlarida yozilgan):\n" + schema;
    }

    private String retryMessage(String original, Attempt failed) {
        StringBuilder sb = new StringBuilder(original)
                .append("\n\nOldingi javobing qabul qilinmadi. Xatolar:\n");
        failed.errors().forEach(e -> sb.append("- ").append(e).append('\n'));
        if (failed.raw() != null && !failed.raw().isBlank()) {
            sb.append("\nOldingi javob:\n").append(failed.raw()).append('\n');
        }
        sb.append("\nXatolarni tuzatib, to'liq JSON'ni qaytadan yubor. Faqat JSON.");
        return sb.toString();
    }

    private Attempt attempt(String userMessage, String topic) {
        Reply reply = call(userMessage);
        if ("refusal".equals(reply.stopReason())) {
            throw new ContentGenerationException("Claude bu mavzuda javob berishdan bosh tortdi");
        }
        List<String> errors = new ArrayList<>();
        if ("max_tokens".equals(reply.stopReason())) {
            errors.add("javob max_tokens chegarasida kesildi, qisqaroq yoz");
            return new Attempt(null, reply.text(), errors);
        }
        ContentPackage pkg;
        try {
            pkg = mapper.readValue(JsonExtractor.extract(reply.text()), ContentPackage.class);
        } catch (JsonProcessingException e) {
            errors.add("JSON xato: " + e.getOriginalMessage());
            return new Attempt(null, reply.text(), errors);
        } catch (IllegalArgumentException e) {
            errors.add("JSON xato: " + e.getMessage());
            return new Attempt(null, reply.text(), errors);
        }
        if (pkg.topic() == null || pkg.topic().isBlank()) {
            pkg = pkg.withTopic(topic);
        }
        errors.addAll(validator.validate(pkg));
        return new Attempt(pkg, reply.text(), errors);
    }

    private Reply call(String userMessage) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.model());
        body.put("max_tokens", config.maxTokens());
        body.put("system", systemPrompt);
        body.put("messages", List.of(Map.of("role", "user", "content", userMessage)));
        boolean fallback = FALLBACK_MODELS.contains(config.model());
        if (fallback) {
            body.put("fallbacks", "default");
        }

        JsonNode response;
        try {
            response = http.post()
                    .uri("/v1/messages")
                    .header("x-api-key", config.apiKey())
                    .header("anthropic-version", API_VERSION)
                    .headers(h -> {
                        if (fallback) {
                            h.add("anthropic-beta", FALLBACK_BETA);
                        }
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw new ContentGenerationException(
                    "Claude API xatosi " + e.getStatusCode().value() + ": " + apiErrorMessage(e), e);
        } catch (ResourceAccessException e) {
            throw new ContentGenerationException("Claude API'ga ulanib bo'lmadi: " + e.getMessage(), e);
        }
        if (response == null) {
            throw new ContentGenerationException("Claude API bo'sh javob qaytardi");
        }

        // Thinking bloklari ham kelishi mumkin: faqat text bloklarini olamiz.
        StringBuilder text = new StringBuilder();
        for (JsonNode block : response.path("content")) {
            if ("text".equals(block.path("type").asText())) {
                text.append(block.path("text").asText());
            }
        }
        return new Reply(text.toString(), response.path("stop_reason").asText(null));
    }

    private String apiErrorMessage(RestClientResponseException e) {
        try {
            JsonNode err = mapper.readTree(e.getResponseBodyAsString());
            String msg = err.path("error").path("message").asText("");
            if (!msg.isBlank()) {
                return msg;
            }
        } catch (IOException ignored) {
            // javob JSON emas
        }
        return e.getStatusText();
    }

    private static String readResource(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Resurs o'qilmadi: " + path, e);
        }
    }

    private record Reply(String text, String stopReason) {
    }

    private record Attempt(ContentPackage pkg, String raw, List<String> errors) {
        boolean ok() {
            return pkg != null && errors.isEmpty();
        }
    }
}
