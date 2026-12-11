package uz.devops.agent.publish;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import uz.devops.agent.draft.Draft;

/**
 * Instagram Graph API (Facebook Login) orqali Reels: resumable upload, shuning uchun public URL kerak emas.
 * 1) /{ig}/media (REELS, resumable) → 2) rupload → 3) status_code FINISHED bo'lguncha kutish → 4) media_publish.
 */
public class InstagramPublisher implements Publisher {

    private static final Logger log = LoggerFactory.getLogger(InstagramPublisher.class);

    public static final String NAME = "Instagram";

    static final String GRAPH = "https://graph.facebook.com";
    static final String RUPLOAD = "https://rupload.facebook.com/ig-api-upload";
    static final int LIMIT_CODE = 9;
    static final int LIMIT_SUBCODE = 2207042;

    private final RestClient http;
    private final ObjectMapper mapper;
    private final String igUserId;
    private final String token;
    private final String version;
    private final Duration pollInterval;
    private final int maxPolls;

    /**
     * @param pollInterval status so'rovlari orasidagi pauza (odatda 5 s)
     * @param maxPolls     ko'pi bilan nechta so'rov (5 s × 60 = 5 daqiqa)
     */
    public InstagramPublisher(RestClient.Builder httpBuilder, ObjectMapper mapper, String igUserId, String token,
                              String version, Duration pollInterval, int maxPolls) {
        if (blank(igUserId) || blank(token)) {
            throw new IllegalArgumentException(
                    "agent.instagram.enabled=true uchun INSTAGRAM_IG_USER_ID va INSTAGRAM_ACCESS_TOKEN kerak");
        }
        this.http = httpBuilder.build();
        this.mapper = mapper;
        this.igUserId = igUserId.strip();
        this.token = token.strip();
        this.version = blank(version) ? "v26.0" : version.strip();
        this.pollInterval = pollInterval;
        this.maxPolls = maxPolls;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public PublishResult publish(Draft d) {
        try {
            Container c = createContainer(d.content().instagramCaption());
            upload(c, d.video());
            waitUntilFinished(c.id());
            String mediaId = publishContainer(c.id());
            return PublishResult.ok(NAME, permalink(mediaId));
        } catch (GraphException e) {
            return PublishResult.fail(NAME, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PublishResult.fail(NAME, "to'xtatildi");
        }
    }

    record Container(String id, String uploadUri) {
    }

    Container createContainer(String caption) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("media_type", "REELS");
        form.add("upload_type", "resumable");
        form.add("caption", caption);
        form.add("share_to_feed", "true");
        form.add("access_token", token);
        JsonNode res = post(GRAPH + "/" + version + "/" + igUserId + "/media", form, "konteyner yaratish");
        String id = res.path("id").asText("");
        if (id.isEmpty()) {
            throw new GraphException("konteyner id qaytmadi");
        }
        String uri = res.path("uri").asText("");
        return new Container(id, uri.isEmpty() ? RUPLOAD + "/" + version + "/" + id : uri);
    }

    void upload(Container c, Path video) {
        long size;
        try {
            size = Files.size(video);
        } catch (IOException e) {
            throw new GraphException("video o'qilmadi: " + video.getFileName());
        }
        JsonNode res;
        try {
            res = http.post()
                    .uri(c.uploadUri())
                    .header("Authorization", "OAuth " + token)
                    .header("offset", "0")
                    .header("file_size", String.valueOf(size))
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(new FileSystemResource(video))
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw graphError(e, "video yuklash");
        } catch (ResourceAccessException e) {
            throw new GraphException("video yuklash: ulanib bo'lmadi (" + hideToken(e.getMessage()) + ")");
        }
        if (res != null && res.has("success") && !res.path("success").asBoolean()) {
            throw new GraphException("video yuklash: " + res.path("message").asText("muvaffaqiyatsiz"));
        }
    }

    void waitUntilFinished(String containerId) throws InterruptedException {
        for (int i = 0; i < maxPolls; i++) {
            JsonNode res = get(GRAPH + "/" + version + "/" + containerId + "?fields=status_code,status&access_token={t}",
                    "holatni tekshirish");
            String code = res.path("status_code").asText("");
            switch (code) {
                case "FINISHED", "PUBLISHED" -> {
                    return;
                }
                case "ERROR", "EXPIRED" -> {
                    String status = res.path("status").asText("");
                    throw new GraphException("video qayta ishlanmadi: " + code + (status.isBlank() ? "" : " (" + status + ")"));
                }
                default -> Thread.sleep(pollInterval.toMillis());
            }
        }
        long waited = pollInterval.multipliedBy(maxPolls).toSeconds();
        throw new GraphException("video " + waited + " s ichida tayyor bo'lmadi");
    }

    String publishContainer(String containerId) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("creation_id", containerId);
        form.add("access_token", token);
        String id = post(GRAPH + "/" + version + "/" + igUserId + "/media_publish", form, "chiqarish")
                .path("id").asText("");
        if (id.isEmpty()) {
            throw new GraphException("chiqarish: media id qaytmadi");
        }
        return id;
    }

    /** Havola olinmasa ham post chiqqan — media id'ni qaytaramiz. */
    String permalink(String mediaId) {
        try {
            String link = get(GRAPH + "/" + version + "/" + mediaId + "?fields=permalink&access_token={t}", "havola")
                    .path("permalink").asText("");
            return link.isBlank() ? "media_id=" + mediaId : link;
        } catch (GraphException e) {
            log.warn("Instagram permalink olinmadi: {}", e.getMessage());
            return "media_id=" + mediaId;
        }
    }

    private JsonNode post(String url, MultiValueMap<String, String> form, String step) {
        try {
            JsonNode res = http.post().uri(url)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            return res == null ? mapper.createObjectNode() : res;
        } catch (RestClientResponseException e) {
            throw graphError(e, step);
        } catch (ResourceAccessException e) {
            throw new GraphException(step + ": ulanib bo'lmadi (" + hideToken(e.getMessage()) + ")");
        }
    }

    private JsonNode get(String urlTemplate, String step) {
        try {
            JsonNode res = http.get().uri(urlTemplate, token).retrieve().body(JsonNode.class);
            return res == null ? mapper.createObjectNode() : res;
        } catch (RestClientResponseException e) {
            throw graphError(e, step);
        } catch (ResourceAccessException e) {
            throw new GraphException(step + ": ulanib bo'lmadi (" + hideToken(e.getMessage()) + ")");
        }
    }

    private GraphException graphError(RestClientResponseException e, String step) {
        try {
            JsonNode err = mapper.readTree(e.getResponseBodyAsString()).path("error");
            int code = err.path("code").asInt(0);
            int subcode = err.path("error_subcode").asInt(0);
            if (code == LIMIT_CODE && subcode == LIMIT_SUBCODE) {
                return new GraphException("kunlik API post limiti tugagan. 24 soatdan keyin qayta urinib ko'ring");
            }
            String msg = err.path("error_user_msg").asText("");
            if (msg.isBlank()) {
                msg = err.path("message").asText("");
            }
            if (!msg.isBlank()) {
                return new GraphException(step + ": " + hideToken(msg) + " (code " + code
                        + (subcode != 0 ? "/" + subcode : "") + ")");
            }
        } catch (IOException ignored) {
            // JSON emas
        }
        return new GraphException(step + ": HTTP " + e.getStatusCode().value());
    }

    private String hideToken(String s) {
        return s == null ? "" : s.replace(token, "***");
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** Admin'ga ko'rsatiladigan bir qatorlik sabab. */
    static class GraphException extends RuntimeException {
        GraphException(String message) {
            super(message);
        }
    }
}
