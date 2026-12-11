package uz.devops.agent.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import uz.devops.agent.bot.TelegramApi.Button;

class TelegramApiTest {

    private static final String BASE = "https://api.telegram.org/bot123:ABC/";

    @TempDir
    Path tmp;

    private MockRestServiceServer server;
    private TelegramApi api;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        api = new TelegramApi(builder, "123:ABC", new ObjectMapper());
    }

    @Test
    void getUpdatesSendsOffsetAndTimeout() {
        server.expect(requestTo(BASE + "getUpdates"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.offset").value(42))
                .andExpect(jsonPath("$.timeout").value(25))
                .andExpect(jsonPath("$.allowed_updates[1]").value("callback_query"))
                .andRespond(ok("[{\"update_id\":42,\"message\":{\"text\":\"hi\"}}]"));

        JsonNode updates = api.getUpdates(42, 25);

        assertThat(updates).hasSize(1);
        assertThat(updates.get(0).path("update_id").asLong()).isEqualTo(42);
    }

    @Test
    void sendMessageWithKeyboard() {
        server.expect(requestTo(BASE + "sendMessage"))
                .andExpect(jsonPath("$.chat_id").value("777"))
                .andExpect(jsonPath("$.text").value("<b>oʻ</b>"))
                .andExpect(jsonPath("$.parse_mode").value("HTML"))
                .andExpect(jsonPath("$.reply_markup.inline_keyboard[0][1].callback_data").value("regen:ab12"))
                .andRespond(ok("{\"message_id\":99}"));

        long id = api.sendMessage(777L, "<b>oʻ</b>",
                TelegramApi.keyboard(new Button("✅", "pub:ab12"), new Button("🔄", "regen:ab12")));

        assertThat(id).isEqualTo(99);
    }

    @Test
    void sendVideoIsMultipartWithUtf8Caption() throws Exception {
        Path video = Files.write(tmp.resolve("final.mp4"), new byte[]{0, 0, 0, 24, 'f', 't', 'y', 'p'});
        server.expect(requestTo(BASE + "sendVideo"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andExpect(request -> {
                    String body = ((MockClientHttpRequest) request).getBodyAsString(StandardCharsets.UTF_8);
                    assertThat(body).contains("name=\"video\"; filename=\"final.mp4\"")
                            .contains("Docker oʻrganamiz 🐳")
                            .contains("name=\"supports_streaming\"")
                            .contains("name=\"width\"")
                            .contains("1080")
                            .contains("name=\"height\"")
                            .contains("1920")
                            .contains("\"inline_keyboard\"");
                })
                .andRespond(ok("{\"message_id\":5}"));

        long id = api.sendVideo("@kanal", video, "Docker oʻrganamiz 🐳", 1080, 1920, 60,
                TelegramApi.keyboard(new Button("x", "y")));

        assertThat(id).isEqualTo(5);
        server.verify();
    }

    @Test
    void apiErrorUsesDescription() {
        server.expect(requestTo(BASE + "sendMessage")).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":false,\"error_code\":400,\"description\":\"Bad Request: can't parse entities\"}"));

        assertThatThrownBy(() -> api.sendMessage(1L, "<b>"))
                .isInstanceOf(TelegramException.class)
                .hasMessage("Telegram sendMessage: Bad Request: can't parse entities");
    }

    @Test
    void tokenIsHiddenAndRequired() {
        assertThat(api.hideToken("I/O error on POST request for \"https://api.telegram.org/bot123:ABC/x\""))
                .doesNotContain("123:ABC").contains("bot***");
        TelegramApi noToken = new TelegramApi(RestClient.builder(), " ", new ObjectMapper());
        assertThatThrownBy(() -> noToken.sendMessage(1L, "x")).hasMessageContaining("TELEGRAM_BOT_TOKEN");
    }

    @Test
    void tooLargeVideoIsRejectedBeforeUpload() throws Exception {
        Path big = tmp.resolve("big.mp4");
        try (var f = new java.io.RandomAccessFile(big.toFile(), "rw")) {
            f.setLength(TelegramApi.MAX_UPLOAD_BYTES + 1);
        }
        assertThatThrownBy(() -> api.sendVideo(1L, big, "c", 1080, 1920, 60, null))
                .hasMessageContaining("≤50 MB");
    }

    private static org.springframework.test.web.client.ResponseCreator ok(String resultJson) {
        return withSuccess("{\"ok\":true,\"result\":" + resultJson + "}", MediaType.APPLICATION_JSON);
    }
}
