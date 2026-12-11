package uz.devops.agent.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class BotPollerTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void advancesOffsetEvenWhenHandlerFails() throws Exception {
        TelegramApi telegram = mock(TelegramApi.class);
        UpdateHandler handler = mock(UpdateHandler.class);
        when(telegram.getUpdates(0, 25)).thenReturn(mapper.readTree("[{\"update_id\":10},{\"update_id\":11}]"));
        when(telegram.getUpdates(12, 25)).thenReturn(mapper.readTree("[]"));
        doThrow(new RuntimeException("buzuq")).when(handler).handle(mapper.readTree("{\"update_id\":10}"));

        BotPoller poller = new BotPoller(telegram, handler);
        poller.pollOnce();
        assertThat(poller.offset()).isEqualTo(12);
        poller.pollOnce();

        verify(handler, times(2)).handle(any());
        verify(telegram).getUpdates(12, 25);
    }

    @Test
    void startsAndStopsGracefully() throws Exception {
        TelegramApi telegram = mock(TelegramApi.class);
        when(telegram.getUpdates(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyInt()))
                .thenAnswer(inv -> {
                    Thread.sleep(50);
                    return mapper.readTree("[]");
                });
        BotPoller poller = new BotPoller(telegram, mock(UpdateHandler.class));

        poller.start();
        assertThat(poller.isRunning()).isTrue();
        Thread.sleep(150);
        poller.stop();

        assertThat(poller.isRunning()).isFalse();
        verify(telegram).deleteWebhook();
    }
}
