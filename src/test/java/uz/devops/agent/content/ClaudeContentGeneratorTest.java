package uz.devops.agent.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import uz.devops.agent.config.AgentProperties;

class ClaudeContentGeneratorTest {

    private static final String URL = "https://api.anthropic.com/v1/messages";

    private MockRestServiceServer server;
    private ClaudeContentGenerator generator;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        generator = new ClaudeContentGenerator(builder,
                new AgentProperties.Anthropic("test-key", "claude-opus-5-5", 16000),
                new ContentValidator(), TestJson.MAPPER);
    }

    @Test
    void validAnswerOnFirstTry() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-api-key", "test-key"))
                .andExpect(header("anthropic-version", "2023-06-01"))
                .andExpect(header("anthropic-beta", ClaudeContentGenerator.FALLBACK_BETA))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.model").value("claude-opus-5-5"))
                .andExpect(jsonPath("$.max_tokens").value(16000))
                .andExpect(jsonPath("$.system").value(Matchers.containsString("DevOps")))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[0].content").value(Matchers.startsWith("Mavzu: Docker nima?")))
                .andRespond(withSuccess(reply("```json\n" + TestJson.validJson() + "\n```", "end_turn"),
                        MediaType.APPLICATION_JSON));

        ContentPackage p = generator.generate("Docker nima?");

        assertThat(p.topic()).isEqualTo("Docker nima?");
        assertThat(p.scenes()).hasSize(5);
        server.verify();
    }

    @Test
    void retriesOnceWithErrorsThenSucceeds() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(reply("{ buzilgan json", "end_turn"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.messages[0].content").value(Matchers.allOf(
                        Matchers.containsString("Oldingi javobing qabul qilinmadi"),
                        Matchers.containsString("JSON xato"),
                        Matchers.containsString("{ buzilgan json"))))
                .andRespond(withSuccess(reply(TestJson.validJson(), "end_turn"), MediaType.APPLICATION_JSON));

        assertThat(generator.generate("Docker nima?").scenes()).hasSize(5);
        server.verify();
    }

    @Test
    void throwsWhenSecondAnswerAlsoInvalid() {
        String noScenes = "{\"telegramPost\":\"a\",\"videoCaption\":\"b\",\"instagramCaption\":\"c\",\"scenes\":[]}";
        server.expect(requestTo(URL)).andRespond(withSuccess(reply(noScenes, "end_turn"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.messages[0].content").value(Matchers.containsString("sahnalar soni")))
                .andRespond(withSuccess(reply(noScenes, "end_turn"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> generator.generate("Docker"))
                .isInstanceOf(ContentGenerationException.class)
                .hasMessageContaining("2 urinishda")
                .hasMessageContaining("sahnalar soni");
        server.verify();
    }

    @Test
    void truncatedAnswerIsRetried() {
        server.expect(requestTo(URL)).andRespond(withSuccess(reply("{\"topic\":", "max_tokens"),
                MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.messages[0].content").value(Matchers.containsString("max_tokens")))
                .andRespond(withSuccess(reply(TestJson.validJson(), "end_turn"), MediaType.APPLICATION_JSON));

        assertThat(generator.generate("Docker").scenes()).hasSize(5);
        server.verify();
    }

    @Test
    void refusalIsNotRetried() {
        server.expect(requestTo(URL)).andRespond(withSuccess(reply("", "refusal"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> generator.generate("Docker"))
                .isInstanceOf(ContentGenerationException.class)
                .hasMessageContaining("bosh tortdi");
        server.verify();
    }

    @Test
    void apiErrorMessageIsSurfaced() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key\"}}"));

        assertThatThrownBy(() -> generator.generate("Docker"))
                .isInstanceOf(ContentGenerationException.class)
                .hasMessage("Claude API xatosi 401: invalid x-api-key");
    }

    @Test
    void missingApiKeyFailsFast() {
        ClaudeContentGenerator noKey = new ClaudeContentGenerator(RestClient.builder(),
                new AgentProperties.Anthropic(" ", "claude-opus-5-5", 16000), new ContentValidator(), TestJson.MAPPER);
        assertThatThrownBy(() -> noKey.generate("Docker")).hasMessageContaining("ANTHROPIC_API_KEY");
    }

    /** Messages API javobi: bo'sh thinking bloki + text bloki. */
    private static String reply(String text, String stopReason) {
        ObjectNode root = TestJson.MAPPER.createObjectNode();
        root.put("id", "msg_test").put("type", "message").put("role", "assistant");
        ArrayNode content = root.putArray("content");
        content.addObject().put("type", "thinking").put("thinking", "").put("signature", "sig");
        content.addObject().put("type", "text").put("text", text);
        root.put("stop_reason", stopReason);
        return root.toString();
    }
}
