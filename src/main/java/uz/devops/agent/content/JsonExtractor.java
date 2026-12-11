package uz.devops.agent.content;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** LLM matnidan JSON obyektni ajratib oladi: ``` o'ramlari va atrofdagi ortiqcha matnni olib tashlaydi. */
public final class JsonExtractor {

    private static final Pattern FENCE = Pattern.compile("```[a-zA-Z]*\\s*(.*?)\\s*```", Pattern.DOTALL);

    private JsonExtractor() {
    }

    public static String extract(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("javob bo'sh");
        }
        String s = raw.strip();
        // O'ram faqat JSON o'zi '{' bilan boshlanmasa qidiriladi: aks holda string ichidagi ``` buzilmasin.
        if (!s.startsWith("{")) {
            Matcher m = FENCE.matcher(s);
            if (m.find()) {
                s = m.group(1).strip();
            }
        }
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("javobda JSON obyekt topilmadi");
        }
        return s.substring(start, end + 1);
    }
}
