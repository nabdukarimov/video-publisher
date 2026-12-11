package uz.devops.agent.media;

import java.nio.file.Path;

public interface TtsClient {

    /**
     * Matnni ovozga aylantirib {@code out} fayliga (mp3) yozadi.
     *
     * @return yozilgan fayl yo'li ({@code out})
     * @throws TtsException sintez muvaffaqiyatsiz bo'lsa
     */
    Path synthesize(String text, Path out);
}
