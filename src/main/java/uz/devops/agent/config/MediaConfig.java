package uz.devops.agent.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import uz.devops.agent.media.AzureTtsClient;
import uz.devops.agent.media.FfmpegRunner;
import uz.devops.agent.media.SilentTtsClient;
import uz.devops.agent.media.SlideRenderer;
import uz.devops.agent.media.SlideTheme;
import uz.devops.agent.media.TtsClient;

/**
 * Media yadrosi (SlideRenderer, TtsClient, FfmpegRunner, VideoAssembler) Spring annotatsiyalarisiz
 * oddiy klasslar; shu yerda {@code @Bean} orqali ulanadi.
 */
@Configuration
public class MediaConfig {

    @Bean
    SlideTheme slideTheme(AgentProperties props) {
        AgentProperties.Media m = props.media();
        return new SlideTheme(m.brand(), m.fontSans(), m.fontMono());
    }

    @Bean
    SlideRenderer slideRenderer(SlideTheme theme) {
        return new SlideRenderer(theme);
    }

    @Bean
    FfmpegRunner ffmpegRunner(AgentProperties props) {
        return new FfmpegRunner(props.media().ffmpegPath(), props.media().ffprobePath(), Duration.ofMinutes(10));
    }

    @Bean
    TtsClient ttsClient(AgentProperties props, FfmpegRunner ffmpeg) {
        AgentProperties.Tts tts = props.tts();
        return switch (tts.provider()) {
            case AZURE -> {
                HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
                JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
                factory.setReadTimeout(Duration.ofSeconds(60));
                yield new AzureTtsClient(RestClient.builder().requestFactory(factory),
                        tts.azureRegion(), tts.azureKey(), tts.voice());
            }
            case NONE -> new SilentTtsClient(ffmpeg);
        };
    }
}
