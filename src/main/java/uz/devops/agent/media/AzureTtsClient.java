package uz.devops.agent.media;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Azure Speech REST API orqali uz-UZ TTS (mp3, 24 kHz mono). */
public class AzureTtsClient implements TtsClient {

    static final String OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3";
    static final String USER_AGENT = "devops-content-agent";
    static final MediaType SSML = MediaType.parseMediaType("application/ssml+xml");

    private final RestClient http;
    private final String region;
    private final String key;
    private final String voice;

    public AzureTtsClient(RestClient.Builder httpBuilder, String region, String key, String voice) {
        if (isBlank(region) || isBlank(key)) {
            throw new IllegalArgumentException("tts.provider=azure uchun AZURE_SPEECH_KEY va AZURE_SPEECH_REGION kerak");
        }
        this.http = httpBuilder.build();
        this.region = region.strip();
        this.key = key.strip();
        this.voice = isBlank(voice) ? "uz-UZ-MadinaNeural" : voice.strip();
    }

    @Override
    public Path synthesize(String text, Path out) {
        if (isBlank(text)) {
            throw new TtsException("TTS uchun matn bo'sh");
        }
        byte[] audio;
        try {
            audio = http.post()
                    .uri("https://{region}.tts.speech.microsoft.com/cognitiveservices/v1", region)
                    .header("Ocp-Apim-Subscription-Key", key)
                    .header("X-Microsoft-OutputFormat", OUTPUT_FORMAT)
                    .header("User-Agent", USER_AGENT)
                    .contentType(SSML)
                    // String body ISO-8859-1 bilan kodlanib ketmasin (ʻ → ?): aniq UTF-8 baytlar
                    .body(ssml(text).getBytes(StandardCharsets.UTF_8))
                    .retrieve()
                    .body(byte[].class);
        } catch (RestClientResponseException e) {
            String detail = e.getResponseBodyAsString().strip();
            throw new TtsException("Azure TTS xatosi " + e.getStatusCode().value()
                    + (detail.isEmpty() ? "" : ": " + detail), e);
        } catch (ResourceAccessException e) {
            throw new TtsException("Azure TTS'ga ulanib bo'lmadi: " + e.getMessage(), e);
        }
        if (audio == null || audio.length == 0) {
            throw new TtsException("Azure TTS bo'sh audio qaytardi");
        }
        try {
            SilentTtsClient.createParent(out);
            Files.write(out, audio);
        } catch (IOException e) {
            throw new TtsException("Audio yozilmadi: " + out, e);
        }
        return out;
    }

    String ssml(String text) {
        return "<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xml:lang=\"uz-UZ\">"
                + "<voice name=\"" + escapeXml(voice) + "\">" + escapeXml(text.strip()) + "</voice></speak>";
    }

    static String escapeXml(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                default -> {
                    // XML 1.0'da ruxsat etilmagan boshqaruv belgilarini tashlab yuboramiz
                    if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
