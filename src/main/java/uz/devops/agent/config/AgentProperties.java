package uz.devops.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Barcha sozlamalar {@code agent.*} prefiksi ostida; qiymatlar application.yml orqali env'dan keladi.
 */
@ConfigurationProperties(prefix = "agent")
public record AgentProperties(
        Anthropic anthropic,
        Telegram telegram,
        Instagram instagram,
        Tts tts,
        Media media,
        String sampleFile,
        @DefaultValue("Asia/Tashkent") java.time.ZoneId timezone) {

    public record Anthropic(
            String apiKey,
            @DefaultValue("claude-opus-5-5") String model,
            @DefaultValue("16000") int maxTokens) {
    }

    public record Telegram(
            String botToken,
            Long adminChatId,
            String channelId) {
    }

    public record Instagram(
            @DefaultValue("false") boolean enabled,
            String igUserId,
            String accessToken,
            @DefaultValue("v26.0") String apiVersion) {
    }

    public record Tts(
            @DefaultValue("none") Provider provider,
            String azureKey,
            String azureRegion,
            @DefaultValue("uz-UZ-MadinaNeural") String voice) {

        public enum Provider { AZURE, NONE }
    }

    public record Media(
            @DefaultValue("./work") String workDir,
            @DefaultValue("ffmpeg") String ffmpegPath,
            @DefaultValue("ffprobe") String ffprobePath,
            @DefaultValue("DevOps Oson") String brand,
            @DefaultValue("DejaVu Sans") String fontSans,
            @DefaultValue("DejaVu Sans Mono") String fontMono) {
    }
}
