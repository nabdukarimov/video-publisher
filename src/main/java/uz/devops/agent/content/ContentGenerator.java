package uz.devops.agent.content;

public interface ContentGenerator {

    /**
     * Mavzu bo'yicha validatsiyadan o'tgan kontent paketini qaytaradi.
     *
     * @throws ContentGenerationException kontent olinmasa yoki yaroqsiz bo'lsa
     */
    ContentPackage generate(String topic);
}
