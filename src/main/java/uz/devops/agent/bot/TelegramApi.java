package uz.devops.agent.bot;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Telegram Bot API ({@code https://api.telegram.org/bot{token}/...}) ning bizga kerakli qismi. */
public class TelegramApi {

    /** Oddiy Bot API orqali yuboriladigan fayl chegarasi. */
    public static final long MAX_UPLOAD_BYTES = 50L * 1024 * 1024;

    private static final MediaType TEXT_UTF8 = MediaType.parseMediaType("text/plain;charset=UTF-8");

    private final RestClient http;
    private final String token;
    private final ObjectMapper mapper;

    public TelegramApi(RestClient.Builder httpBuilder, String token, ObjectMapper mapper) {
        this.token = token == null ? "" : token.strip();
        // token URI o'zgaruvchisi bo'lsa ':' → %3A kodlanadi; base URL'da literal qoladi
        this.http = httpBuilder.baseUrl("https://api.telegram.org/bot" + this.token).build();
        this.mapper = mapper;
    }

    /** Inline tugma. */
    public record Button(String text, String callbackData) {
    }

    /** Bitta qatordagi inline tugmalar. */
    public static Map<String, Object> keyboard(Button... row) {
        List<Map<String, String>> buttons = new ArrayList<>();
        for (Button b : row) {
            buttons.add(Map.of("text", b.text(), "callback_data", b.callbackData()));
        }
        return Map.of("inline_keyboard", List.of(buttons));
    }

    /** Bo'sh klaviatura: tugmalarni olib tashlash uchun. */
    public static Map<String, Object> noKeyboard() {
        return Map.of("inline_keyboard", List.of());
    }

    /** Long polling; {@code result} massivini qaytaradi. */
    public JsonNode getUpdates(long offset, int timeoutSeconds) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("offset", offset);
        body.put("timeout", timeoutSeconds);
        body.put("allowed_updates", List.of("message", "callback_query"));
        return call("getUpdates", body);
    }

    public void deleteWebhook() {
        call("deleteWebhook", Map.of("drop_pending_updates", false));
    }

    /** HTML xabar yuboradi; message_id qaytaradi. */
    public long sendMessage(Object chatId, String html, Map<String, Object> replyMarkup) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", String.valueOf(chatId));
        body.put("text", html);
        body.put("parse_mode", "HTML");
        body.put("link_preview_options", Map.of("is_disabled", true));
        if (replyMarkup != null) {
            body.put("reply_markup", replyMarkup);
        }
        return call("sendMessage", body).path("message_id").asLong();
    }

    public long sendMessage(Object chatId, String html) {
        return sendMessage(chatId, html, null);
    }

    /** Videoni multipart bilan yuklaydi; message_id qaytaradi. */
    public long sendVideo(Object chatId, Path video, String captionHtml, int width, int height, int durationSeconds,
                          Map<String, Object> replyMarkup) {
        long size;
        try {
            size = Files.size(video);
        } catch (IOException e) {
            throw new TelegramException("Video fayl o'qilmadi: " + video.getFileName(), e);
        }
        if (size > MAX_UPLOAD_BYTES) {
            throw new TelegramException("Video " + size / (1024 * 1024) + " MB: Bot API orqali ≤50 MB yuborish mumkin");
        }
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("chat_id", text(String.valueOf(chatId)));
        form.add("video", new FileSystemResource(video));
        if (captionHtml != null && !captionHtml.isBlank()) {
            form.add("caption", text(captionHtml));
            form.add("parse_mode", text("HTML"));
        }
        form.add("width", text(String.valueOf(width)));
        form.add("height", text(String.valueOf(height)));
        form.add("duration", text(String.valueOf(durationSeconds)));
        form.add("supports_streaming", text("true"));
        if (replyMarkup != null) {
            form.add("reply_markup", text(json(replyMarkup)));
        }
        return call("sendVideo", form).path("message_id").asLong();
    }

    public void answerCallbackQuery(String callbackQueryId, String text) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("callback_query_id", callbackQueryId);
        if (text != null) {
            body.put("text", text);
        }
        call("answerCallbackQuery", body);
    }

    public void editMessageReplyMarkup(Object chatId, long messageId, Map<String, Object> replyMarkup) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", String.valueOf(chatId));
        body.put("message_id", messageId);
        body.put("reply_markup", replyMarkup == null ? noKeyboard() : replyMarkup);
        call("editMessageReplyMarkup", body);
    }

    private JsonNode call(String method, Object body) {
        if (token.isEmpty()) {
            throw new TelegramException("TELEGRAM_BOT_TOKEN berilmagan");
        }
        MediaType type = body instanceof MultiValueMap ? MediaType.MULTIPART_FORM_DATA : MediaType.APPLICATION_JSON;
        JsonNode response;
        try {
            response = http.post()
                    .uri("/{method}", method)
                    .contentType(type)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw new TelegramException("Telegram " + method + ": " + description(e));
        } catch (ResourceAccessException e) {
            // xabarda URL (token bilan) bo'lishi mumkin — yashiramiz
            throw new TelegramException("Telegram'ga ulanib bo'lmadi: " + hideToken(e.getMessage()));
        }
        if (response == null || !response.path("ok").asBoolean(false)) {
            String d = response == null ? "bo'sh javob" : response.path("description").asText("noma'lum xato");
            throw new TelegramException("Telegram " + method + ": " + d);
        }
        return response.path("result");
    }

    private String description(RestClientResponseException e) {
        try {
            JsonNode err = mapper.readTree(e.getResponseBodyAsString());
            String d = err.path("description").asText("");
            if (!d.isBlank()) {
                return d;
            }
        } catch (IOException ignored) {
            // JSON emas
        }
        return e.getStatusCode().value() + " " + e.getStatusText();
    }

    String hideToken(String s) {
        return s == null || token.isEmpty() ? s : s.replace(token, "***");
    }

    private String json(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** Multipart matn qismi aniq UTF-8 bilan (oʻ, emoji buzilmasin). */
    private static HttpEntity<String> text(String value) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(TEXT_UTF8);
        return new HttpEntity<>(value, h);
    }
}
