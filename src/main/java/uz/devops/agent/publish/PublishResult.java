package uz.devops.agent.publish;

/**
 * @param reference muvaffaqiyatda: post havolasi yoki id (bo'lmasa null)
 * @param error     xatoda: bir qatorlik sabab
 */
public record PublishResult(String platform, boolean success, String reference, String error) {

    public static PublishResult ok(String platform, String reference) {
        return new PublishResult(platform, true, reference, null);
    }

    public static PublishResult fail(String platform, String error) {
        return new PublishResult(platform, false, null, error);
    }
}
