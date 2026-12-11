package uz.devops.agent.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.draft.Draft;

class InstagramPublisherTest {

    private static final String G = "https://graph.facebook.com/v26.0/";

    @TempDir
    Path tmp;

    private MockRestServiceServer server;
    private InstagramPublisher publisher;
    private Draft draft;
    private final byte[] mp4 = {0, 0, 0, 24, 'f', 't', 'y', 'p', 1, 2, 3};

    @BeforeEach
    void setUp() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        publisher = new InstagramPublisher(builder, new ObjectMapper(), "1784", "TOK", "v26.0", Duration.ZERO, 3);
        Path video = Files.write(tmp.resolve("final.mp4"), mp4);
        draft = Draft.create("ab12", "Docker")
                .withContent(new ContentPackage("Docker", "p", "c", "Docker oʻrganamiz #docker", List.of()))
                .withVideo(video, 60);
    }

    @Test
    void resumableUploadHappyPath() {
        server.expect(requestTo(G + "1784/media"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().formData(form(
                        "media_type", "REELS", "upload_type", "resumable", "caption", "Docker oʻrganamiz #docker",
                        "share_to_feed", "true", "access_token", "TOK")))
                .andRespond(json("{\"id\":\"C1\",\"uri\":\"https://rupload.facebook.com/ig-api-upload/v26.0/C1\"}"));
        server.expect(requestTo("https://rupload.facebook.com/ig-api-upload/v26.0/C1"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "OAuth TOK"))
                .andExpect(header("offset", "0"))
                .andExpect(header("file_size", String.valueOf(mp4.length)))
                .andExpect(content().bytes(mp4))
                .andRespond(json("{\"success\":true,\"message\":\"Upload successful.\"}"));
        server.expect(requestTo(startsWith(G + "C1?")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("fields", "status_code,status"))
                .andExpect(queryParam("access_token", "TOK"))
                .andRespond(json("{\"status_code\":\"IN_PROGRESS\"}"));
        server.expect(requestTo(startsWith(G + "C1?"))).andRespond(json("{\"status_code\":\"FINISHED\"}"));
        server.expect(requestTo(G + "1784/media_publish"))
                .andExpect(content().formData(form("creation_id", "C1", "access_token", "TOK")))
                .andRespond(json("{\"id\":\"M9\"}"));
        server.expect(requestTo(startsWith(G + "M9?")))
                .andExpect(queryParam("fields", "permalink"))
                .andRespond(json("{\"permalink\":\"https://www.instagram.com/reel/abc/\"}"));

        PublishResult r = publisher.publish(draft);

        assertThat(r).isEqualTo(PublishResult.ok("Instagram", "https://www.instagram.com/reel/abc/"));
        server.verify();
    }

    @Test
    void processingErrorIsReported() {
        expectCreateAndUpload();
        server.expect(requestTo(startsWith(G + "C1?")))
                .andRespond(json("{\"status_code\":\"ERROR\",\"status\":\"Error: unsupported audio\"}"));

        PublishResult r = publisher.publish(draft);

        assertThat(r.success()).isFalse();
        assertThat(r.error()).isEqualTo("video qayta ishlanmadi: ERROR (Error: unsupported audio)");
    }

    @Test
    void pollingTimesOut() {
        expectCreateAndUpload();
        for (int i = 0; i < 3; i++) {
            server.expect(requestTo(startsWith(G + "C1?"))).andRespond(json("{\"status_code\":\"IN_PROGRESS\"}"));
        }
        assertThat(publisher.publish(draft).error()).contains("tayyor bo'lmadi");
        server.verify();
    }

    @Test
    void dailyLimitGetsFriendlyMessage() {
        server.expect(requestTo(G + "1784/media")).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"message\":\"Application request limit reached\",\"code\":9,"
                        + "\"error_subcode\":2207042}}"));

        assertThat(publisher.publish(draft).error()).isEqualTo(
                "kunlik API post limiti tugagan. 24 soatdan keyin qayta urinib ko'ring");
    }

    @Test
    void graphErrorMessageHidesToken() {
        server.expect(requestTo(G + "1784/media")).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"message\":\"Invalid OAuth access token TOK\",\"code\":190}}"));

        assertThat(publisher.publish(draft).error())
                .isEqualTo("konteyner yaratish: Invalid OAuth access token *** (code 190)");
    }

    @Test
    void requiresCredentials() {
        assertThatThrownBy(() -> new InstagramPublisher(RestClient.builder(), new ObjectMapper(), "", "t", "v26.0",
                Duration.ZERO, 1)).hasMessageContaining("INSTAGRAM_IG_USER_ID");
    }

    private void expectCreateAndUpload() {
        server.expect(requestTo(G + "1784/media")).andRespond(json("{\"id\":\"C1\"}"));
        // uri qaytmasa, rupload URL id'dan yasaladi
        server.expect(requestTo("https://rupload.facebook.com/ig-api-upload/v26.0/C1"))
                .andRespond(json("{\"success\":true}"));
    }

    private static org.springframework.test.web.client.ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }

    private static org.springframework.util.MultiValueMap<String, String> form(String... kv) {
        org.springframework.util.LinkedMultiValueMap<String, String> m = new org.springframework.util.LinkedMultiValueMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.add(kv[i], kv[i + 1]);
        }
        return m;
    }
}
