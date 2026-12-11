package uz.devops.agent.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.devops.agent.media.SlideRenderer;
import uz.devops.agent.media.SlideTheme;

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
}
