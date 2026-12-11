package uz.devops.agent.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.RestClient;
import uz.devops.agent.bot.BotPoller;
import uz.devops.agent.bot.TelegramApi;
import uz.devops.agent.bot.UpdateHandler;
import uz.devops.agent.content.ContentGenerator;
import uz.devops.agent.draft.DraftStore;
import uz.devops.agent.media.VideoService;
import uz.devops.agent.pipeline.ContentPipeline;
import uz.devops.agent.publish.Publisher;

@Configuration
public class BotConfig {

    private static final Logger log = LoggerFactory.getLogger(BotConfig.class);

    @Bean
    TelegramApi telegramApi(AgentProperties props, ObjectMapper mapper) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        // long polling 25 s + video yuklash (≤50 MB) uchun zaxira
        factory.setReadTimeout(Duration.ofMinutes(3));
        return new TelegramApi(RestClient.builder().requestFactory(factory), props.telegram().botToken(), mapper);
    }

    /** Generatsiya + video uchun fon thread'lari (ffmpeg og'ir: ko'pi bilan 2 ta parallel). */
    @Bean(destroyMethod = "shutdown")
    ThreadPoolTaskExecutor pipelineExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(2);
        ex.setMaxPoolSize(2);
        ex.setQueueCapacity(20);
        ex.setThreadNamePrefix("pipeline-");
        ex.initialize();
        return ex;
    }

    @Bean
    ContentPipeline contentPipeline(ContentGenerator generator, VideoService videoService, DraftStore drafts,
                                    TelegramApi telegram, AgentProperties props,
                                    @Qualifier("pipelineExecutor") Executor executor, List<Publisher> publishers) {
        return new ContentPipeline(generator, videoService, drafts, telegram, props.telegram().adminChatId(), executor,
                publishers);
    }

    @Bean
    UpdateHandler updateHandler(TelegramApi telegram, ContentPipeline pipeline, AgentProperties props) {
        return new UpdateHandler(telegram, pipeline, props.telegram().adminChatId(), props.timezone());
    }

    /** Sample rejimida va token berilmaganda bot ishga tushmaydi. */
    @Bean(destroyMethod = "stop")
    @ConditionalOnExpression("'${agent.sample-file:}'.isBlank() && !'${agent.telegram.bot-token:}'.isBlank()")
    BotPoller botPoller(TelegramApi telegram, UpdateHandler handler, AgentProperties props) {
        if (props.telegram().adminChatId() == null) {
            log.warn("TELEGRAM_ADMIN_CHAT_ID berilmagan: bot hech kimning xabarini qabul qilmaydi");
        }
        return new BotPoller(telegram, handler);
    }

    @Bean
    @ConditionalOnExpression("'${agent.sample-file:}'.isBlank() && !'${agent.telegram.bot-token:}'.isBlank()")
    ApplicationListener<ApplicationReadyEvent> botPollerStarter(BotPoller poller) {
        return event -> poller.start();
    }
}
