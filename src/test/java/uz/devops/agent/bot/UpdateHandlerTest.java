package uz.devops.agent.bot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import uz.devops.agent.pipeline.ContentPipeline;

class UpdateHandlerTest {

    private static final long ADMIN = 777L;
    private final ObjectMapper mapper = new ObjectMapper();
    private final TelegramApi telegram = mock(TelegramApi.class);
    private final ContentPipeline pipeline = mock(ContentPipeline.class);
    private final UpdateHandler handler = new UpdateHandler(telegram, pipeline, ADMIN);

    @Test
    void ignoresMessagesFromOtherChats() throws Exception {
        handler.handle(message(123, "Docker nima?"));
        verifyNoInteractions(telegram, pipeline);
    }

    @Test
    void startShowsHelp() throws Exception {
        handler.handle(message(ADMIN, "/start"));
        verify(telegram).sendMessage(eq(ADMIN), contains("mavzu"));
        verifyNoInteractions(pipeline);
    }

    @Test
    void plainTextStartsGenerationAfterNotice() throws Exception {
        handler.handle(message(ADMIN, "  Docker <volume> nima?  "));

        InOrder order = inOrder(telegram, pipeline);
        order.verify(telegram).sendMessage(eq(ADMIN), contains("⏳ Tayyorlanmoqda: <b>Docker &lt;volume&gt; nima?</b>"));
        order.verify(pipeline).generate("Docker <volume> nima?");
    }

    @Test
    void generationStartErrorIsReportedInOneLine() throws Exception {
        when(pipeline.generate(anyString())).thenThrow(new IllegalStateException("navbat to'la"));
        handler.handle(message(ADMIN, "Docker"));
        verify(telegram).sendMessage(ADMIN, "❌ Boshlab bo'lmadi: navbat to'la");
    }

    @Test
    void cancelCallbackAnswersAndRemovesButtons() throws Exception {
        when(pipeline.cancel("ab12")).thenReturn(true);
        handler.handle(callback(ADMIN, "cancel:ab12"));

        verify(pipeline).cancel("ab12");
        verify(telegram).answerCallbackQuery("cb1", "Bekor qilindi");
        verify(telegram).editMessageReplyMarkup(ADMIN, 55L, null);
    }

    @Test
    void rejectedRegenKeepsButtons() throws Exception {
        when(pipeline.regenerate("ab12")).thenReturn(false);
        handler.handle(callback(ADMIN, "regen:ab12"));

        verify(telegram).answerCallbackQuery("cb1", "Bu draft allaqachon yopilgan");
        verify(telegram, never()).editMessageReplyMarkup(any(), anyLong(), any());
    }

    @Test
    void callbackFromOtherChatIsRefused() throws Exception {
        handler.handle(callback(123, "pub:ab12"));
        verify(telegram).answerCallbackQuery("cb1", "Ruxsat yo'q");
        verifyNoInteractions(pipeline);
    }

    @Test
    void publishCallbackDelegates() throws Exception {
        handler.handle(callback(ADMIN, "pub:ab12"));
        verify(pipeline).publish("ab12");
        verify(telegram).answerCallbackQuery("cb1", "Bu draft allaqachon yopilgan");
    }

    @Test
    void retryCallbackPassesPlatform() throws Exception {
        when(pipeline.retry("ab12", "instagram")).thenReturn(true);
        handler.handle(callback(ADMIN, "retry:ab12:instagram"));
        verify(telegram).answerCallbackQuery("cb1", "Qayta urinilmoqda…");
        verify(telegram).editMessageReplyMarkup(ADMIN, 55L, null);
    }

    private JsonNode message(long chatId, String text) throws Exception {
        return mapper.readTree("{\"update_id\":1,\"message\":{\"message_id\":10,\"chat\":{\"id\":" + chatId
                + "},\"text\":" + mapper.writeValueAsString(text) + "}}");
    }

    private JsonNode callback(long chatId, String data) throws Exception {
        return mapper.readTree("{\"update_id\":2,\"callback_query\":{\"id\":\"cb1\",\"data\":\"" + data
                + "\",\"message\":{\"message_id\":55,\"chat\":{\"id\":" + chatId + "}}}}");
    }
}
