package uz.devops.agent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import uz.devops.agent.config.AgentProperties;

@SpringBootTest(properties = {
        "agent.tts.provider=azure",
        "agent.tts.azure-key=test-key",
        "agent.tts.azure-region=westeurope",
        "agent.telegram.admin-chat-id=12345",
        "agent.media.brand=Test Brand"
})
class AgentPropertiesTest {

    @Autowired
    AgentProperties props;

    @Test
    void bindsAllSections() {
        assertThat(props.anthropic().model()).isNotBlank();
        assertThat(props.anthropic().maxTokens()).isPositive();
        assertThat(props.telegram().adminChatId()).isEqualTo(12345L);
        assertThat(props.instagram().enabled()).isFalse();
        assertThat(props.instagram().apiVersion()).isEqualTo("v26.0");
        assertThat(props.tts().provider()).isEqualTo(AgentProperties.Tts.Provider.AZURE);
        assertThat(props.tts().voice()).isEqualTo("uz-UZ-MadinaNeural");
        assertThat(props.media().brand()).isEqualTo("Test Brand");
        assertThat(props.media().ffmpegPath()).isEqualTo("ffmpeg");
    }
}
