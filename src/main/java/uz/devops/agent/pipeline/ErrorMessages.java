package uz.devops.agent.pipeline;

import uz.devops.agent.bot.TelegramException;
import uz.devops.agent.content.ContentGenerationException;
import uz.devops.agent.media.FfmpegException;
import uz.devops.agent.media.TtsException;

/** Admin'ga ko'rsatiladigan bir qatorlik sabab (stack trace'siz). */
public final class ErrorMessages {

    static final int MAX_LENGTH = 300;

    private ErrorMessages() {
    }

    public static String oneLine(Throwable e) {
        Throwable t = e;
        // CompletionException / UncheckedIOException kabi o'ramlarni ochamiz
        while (t.getCause() != null && (t.getMessage() == null || t instanceof java.util.concurrent.CompletionException)) {
            t = t.getCause();
        }
        String msg = t.getMessage();
        boolean known = t instanceof ContentGenerationException || t instanceof TtsException
                || t instanceof FfmpegException || t instanceof TelegramException
                || t instanceof IllegalStateException || t instanceof IllegalArgumentException;
        String text = msg == null || msg.isBlank() ? t.getClass().getSimpleName()
                : known ? msg : t.getClass().getSimpleName() + ": " + msg;
        text = text.replaceAll("\\s+", " ").strip();
        return text.length() <= MAX_LENGTH ? text : text.substring(0, MAX_LENGTH - 1) + "…";
    }
}
