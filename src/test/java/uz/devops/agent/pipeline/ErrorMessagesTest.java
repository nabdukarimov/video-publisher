package uz.devops.agent.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.Test;
import uz.devops.agent.media.TtsException;

class ErrorMessagesTest {

    @Test
    void knownExceptionsShowMessageOnly() {
        assertThat(ErrorMessages.oneLine(new TtsException("Azure TTS xatosi 401"))).isEqualTo("Azure TTS xatosi 401");
    }

    @Test
    void unknownExceptionsGetTypeAndAreSingleLine() {
        assertThat(ErrorMessages.oneLine(new UncheckedIOException("disk\nto'la", new IOException("x"))))
                .isEqualTo("UncheckedIOException: disk to'la");
        assertThat(ErrorMessages.oneLine(new NullPointerException())).isEqualTo("NullPointerException");
    }

    @Test
    void longMessagesAreTruncated() {
        assertThat(ErrorMessages.oneLine(new IllegalStateException("x".repeat(1000)))).hasSize(300).endsWith("…");
    }
}
