package uz.devops.agent.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import uz.devops.agent.bot.TelegramApi;
import uz.devops.agent.bot.TelegramException;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.draft.Draft;

class TelegramPublisherTest {

    private final TelegramApi telegram = mock(TelegramApi.class);
    private final Draft draft = Draft.create("ab12", "Docker")
            .withContent(new ContentPackage("Docker", "<b>post</b>", "cap", "ig", List.of()))
            .withVideo(Path.of("/v.mp4"), 61.6);

    @Test
    void sendsVideoThenPost() {
        when(telegram.sendVideo(any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(), any())).thenReturn(10L);
        when(telegram.sendMessage(eq("@kanal"), anyString())).thenReturn(11L);

        PublishResult r = new TelegramPublisher(telegram, "@kanal").publish(draft);

        assertThat(r).isEqualTo(PublishResult.ok("Telegram", "https://t.me/kanal/11"));
        InOrder order = inOrder(telegram);
        order.verify(telegram).sendVideo("@kanal", Path.of("/v.mp4"), "cap", 1080, 1920, 62, null);
        order.verify(telegram).sendMessage("@kanal", "<b>post</b>");
    }

    @Test
    void postFailureMentionsAlreadySentVideo() {
        when(telegram.sendVideo(any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(), any())).thenReturn(10L);
        when(telegram.sendMessage(anyString(), anyString()))
                .thenThrow(new TelegramException("Telegram sendMessage: can't parse entities"));

        PublishResult r = new TelegramPublisher(telegram, "-1001234").publish(draft);

        assertThat(r.success()).isFalse();
        assertThat(r.error()).isEqualTo("video chiqdi (message_id=10), post chiqmadi: Telegram sendMessage: can't parse entities");
    }

    @Test
    void missingChannelFailsWithoutCalls() {
        assertThat(new TelegramPublisher(telegram, " ").publish(draft).error()).contains("TELEGRAM_CHANNEL_ID");
        verifyNoInteractions(telegram);
    }
}
