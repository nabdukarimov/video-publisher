package uz.devops.agent.content;

/** Kontent generatsiyasi xatosi; xabari admin'ga bir qatorlik sabab sifatida ko'rsatilishi mumkin. */
public class ContentGenerationException extends RuntimeException {

    public ContentGenerationException(String message) {
        super(message);
    }

    public ContentGenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
