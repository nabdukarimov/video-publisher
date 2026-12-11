package uz.devops.agent.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AzureTtsClientTest {

    private static final String URL = "https://westeurope.tts.speech.microsoft.com/cognitiveservices/v1";

    @TempDir
    Path tmp;

    private MockRestServiceServer server;
    private AzureTtsClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AzureTtsClient(builder, "westeurope", "secret", "uz-UZ-SardorNeural");
    }

    @Test
    void postsSsmlAndWritesMp3() throws Exception {
        byte[] mp3 = {0x49, 0x44, 0x33, 1, 2, 3};
        String expectedSsml = "<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xml:lang=\"uz-UZ\">"
                + "<voice name=\"uz-UZ-SardorNeural\">Docker &amp; Kubernetes: &lt;b&gt; &quot;oʻrganamiz&quot;</voice></speak>";
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Ocp-Apim-Subscription-Key", "secret"))
                .andExpect(header("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3"))
                .andExpect(header("User-Agent", AzureTtsClient.USER_AGENT))
                .andExpect(content().contentTypeCompatibleWith(MediaType.parseMediaType("application/ssml+xml")))
                .andExpect(content().bytes(expectedSsml.getBytes(StandardCharsets.UTF_8)))
                .andRespond(withSuccess(mp3, MediaType.parseMediaType("audio/mpeg")));

        Path out = client.synthesize(" Docker & Kubernetes: <b> \"oʻrganamiz\" ", tmp.resolve("a/voice.mp3"));

        assertThat(Files.readAllBytes(out)).isEqualTo(mp3);
        server.verify();
    }

    @Test
    void httpErrorBecomesTtsException() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.synthesize("salom", tmp.resolve("v.mp3")))
                .isInstanceOf(TtsException.class)
                .hasMessageStartingWith("Azure TTS xatosi 401");
    }

    @Test
    void blankTextIsRejected() {
        assertThatThrownBy(() -> client.synthesize("  ", tmp.resolve("v.mp3"))).isInstanceOf(TtsException.class);
    }

    @Test
    void missingKeyFailsAtConstruction() {
        assertThatThrownBy(() -> new AzureTtsClient(RestClient.builder(), "westeurope", "", "v"))
                .hasMessageContaining("AZURE_SPEECH_KEY");
    }

    @Test
    void escapesXmlSpecialAndControlChars() {
        assertThat(AzureTtsClient.escapeXml("a<b>&'\"\u0001c\n")).isEqualTo("a&lt;b&gt;&amp;&apos;&quot;c\n");
    }
}
