package uz.devops.agent.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import uz.devops.agent.content.ClaudeContentGenerator;
import uz.devops.agent.content.ContentGenerator;
import uz.devops.agent.content.ContentValidator;

@Configuration
public class ContentConfig {

    @Bean
    ContentValidator contentValidator() {
        return new ContentValidator();
    }

    @Bean
    ContentGenerator contentGenerator(AgentProperties props, ContentValidator validator, ObjectMapper mapper) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        // Generatsiya (thinking bilan) bir necha daqiqa davom etishi mumkin
        factory.setReadTimeout(Duration.ofMinutes(5));
        return new ClaudeContentGenerator(RestClient.builder().requestFactory(factory),
                props.anthropic(), validator, mapper);
    }
}
