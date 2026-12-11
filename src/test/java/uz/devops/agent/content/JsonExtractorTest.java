package uz.devops.agent.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class JsonExtractorTest {

    @Test
    void plainJsonIsReturnedAsIs() {
        assertThat(JsonExtractor.extract("  {\"a\":1}\n")).isEqualTo("{\"a\":1}");
    }

    @Test
    void stripsJsonFence() {
        assertThat(JsonExtractor.extract("```json\n{\"a\":1}\n```")).isEqualTo("{\"a\":1}");
    }

    @Test
    void stripsBareFenceAndSurroundingText() {
        String raw = "Mana javob:\n```\n{\"a\": {\"b\": 2}}\n```\nOmad!";
        assertThat(JsonExtractor.extract(raw)).isEqualTo("{\"a\": {\"b\": 2}}");
    }

    @Test
    void textAroundJsonWithoutFence() {
        assertThat(JsonExtractor.extract("Javob: {\"a\":1} tamom")).isEqualTo("{\"a\":1}");
    }

    @Test
    void backticksInsideJsonStringAreKept() {
        String json = "{\"post\":\"```bash\\nls\\n```\"}";
        assertThat(JsonExtractor.extract(json)).isEqualTo(json);
    }

    @Test
    void fixtureParsesIntoPackage() throws Exception {
        ContentPackage p = TestJson.MAPPER.readValue(
                JsonExtractor.extract("```json\n" + TestJson.validJson() + "\n```"), ContentPackage.class);
        assertThat(p.scenes()).hasSize(5);
        assertThat(p.scenes().get(3).type()).isEqualTo(SceneType.CODE);
    }

    @Test
    void lowercaseSceneTypeIsAccepted() throws Exception {
        Scene s = TestJson.MAPPER.readValue("{\"type\":\"bullets\",\"title\":\"t\"}", Scene.class);
        assertThat(s.type()).isEqualTo(SceneType.BULLETS);
        assertThat(s.items()).isEmpty();
    }

    @Test
    void noJsonThrows() {
        assertThatThrownBy(() -> JsonExtractor.extract("JSON yo'q")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> JsonExtractor.extract("  ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> JsonExtractor.extract(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
