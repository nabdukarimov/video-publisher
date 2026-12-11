package uz.devops.agent.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import uz.devops.agent.bot.TelegramApi;
import uz.devops.agent.publish.InstagramPublisher;
import uz.devops.agent.publish.TelegramPublisher;

/** Publisher'lar tartibi: avval Telegram (tez), keyin Instagram (video qayta ishlanishini kutadi). */
@Configuration
public class PublishConfig {

    @Bean
    @Order(1)
    TelegramPublisher telegramPublisher(TelegramApi telegram, AgentProperties props) {
        return new TelegramPublisher(telegram, props.telegram().channelId());
    }

    @Bean
    @Order(2)
    @ConditionalOnProperty(prefix = "agent.instagram", name = "enabled", havingValue = "true")
    InstagramPublisher instagramPublisher(AgentProperties props, ObjectMapper mapper) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofMinutes(5)); // katta video yuklash
        AgentProperties.Instagram ig = props.instagram();
        return new InstagramPublisher(RestClient.builder().requestFactory(factory), mapper,
                ig.igUserId(), ig.accessToken(), ig.apiVersion(), Duration.ofSeconds(5), 60);
    }
}
