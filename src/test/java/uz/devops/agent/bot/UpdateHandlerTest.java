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
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import uz.devops.agent.draft.Draft;
import uz.devops.agent.pipeline.PlanItem;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import uz.devops.agent.pipeline.ContentPipeline;

class UpdateHandlerTest {

    private static final long ADMIN = 777L;
    private final ObjectMapper mapper = new ObjectMapper();
    private final TelegramApi telegram = mock(TelegramApi.class);
    private final ContentPipeline pipeline = mock(ContentPipeline.class);
    private final UpdateHandler handler = new UpdateHandler(telegram, pipeline, ADMIN, ZoneId.of("Asia/Tashkent"));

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

    @Test
    @SuppressWarnings("unchecked")
    void planSavesItemsInTashkentTime() throws Exception {
        when(pipeline.plan(org.mockito.ArgumentMatchers.anyList())).thenAnswer(inv -> ((List<PlanItem>) inv.getArgument(0))
                .stream().map(i -> Draft.scheduled("p1", i.topic(), i.publishAt())).toList());

        handler.handle(message(ADMIN, "/plan\n2099-12-15 09:00 Docker nima?"));

        org.mockito.ArgumentCaptor<List<PlanItem>> items = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(pipeline).plan(items.capture());
        // 09:00 Toshkent = 04:00 UTC
        org.assertj.core.api.Assertions.assertThat(items.getValue())
                .containsExactly(new PlanItem(Instant.parse("2099-12-15T04:00:00Z"), "Docker nima?"));
        verify(telegram).sendMessage(ADMIN, "✅ 1 ta mavzu rejalashtirildi (Asia/Tashkent):\n"
                + "• 2099-12-15 09:00 — Docker nima? <code>p1</code>");
    }

    @Test
    void planWithErrorsSavesNothing() throws Exception {
        handler.handle(message(ADMIN, "/plan\n2099-12-15 09:00 OK\nnoto'g'ri qator"));
        verify(pipeline, never()).plan(any());
        verify(telegram).sendMessage(eq(ADMIN), contains("2-qator"));
    }

    @Test
    void emptyPlanListsSchedule() throws Exception {
        when(pipeline.scheduled()).thenReturn(List.of(
                Draft.scheduled("p1", "Docker", Instant.parse("2099-01-01T04:30:00Z"))));
        handler.handle(message(ADMIN, "/plan"));
        verify(telegram).sendMessage(eq(ADMIN), contains("• 2099-01-01 09:30 — Docker <code>p1</code>"));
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
