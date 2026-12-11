package uz.devops.agent.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.content.ContentValidator;
import uz.devops.agent.content.Scene;
import uz.devops.agent.content.SceneType;

class SlideRendererTest {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final SlideTheme theme = new SlideTheme("DevOps Oson", "DejaVu Sans", "DejaVu Sans Mono");
    private final SlideRenderer renderer = new SlideRenderer(theme);

    @Test
    void sampleIsValidAndRendersAllSlides() throws Exception {
        ContentPackage p = MAPPER.readValue(Path.of("samples/docker-basics.json").toFile(), ContentPackage.class);
        assertThat(new ContentValidator().validate(p)).isEmpty();

        // Ko'rib chiqish uchun: target/slides-preview/slide_XX.png
        List<Path> files = renderer.renderAll(p.scenes(), Path.of("target/slides-preview"));

        assertThat(files).hasSize(p.scenes().size());
        for (Path f : files) {
            BufferedImage img = ImageIO.read(f.toFile());
            assertThat(img.getWidth()).isEqualTo(1080);
            assertThat(img.getHeight()).isEqualTo(1920);
            assertThat(distinctColors(img)).as("slayd bo'sh emas: %s", f).isGreaterThan(50);
        }
    }

    @Test
    void uzbekModifierLetterIsDisplayableWithConfiguredFonts() {
        String text = "Oʻzbekiston, gʻoya";
        assertThat(theme.sans(Font.PLAIN).canDisplayUpTo(text)).isEqualTo(-1);
        assertThat(theme.mono(Font.PLAIN).canDisplayUpTo(text)).isEqualTo(-1);
        assertThat(SlideTheme.displayable(theme.sans(Font.PLAIN), text)).isEqualTo(text);
    }

    @Test
    void missingFontFallsBackToLogicalFont() {
        SlideTheme t = new SlideTheme("X", "Yo'q Shrift", "/yoq/fayl.ttf");
        assertThat(t.sans(Font.PLAIN).getName()).isEqualTo(Font.SANS_SERIF);
        assertThat(t.mono(Font.PLAIN).getName()).isEqualTo(Font.MONOSPACED);
    }

    @Test
    void longTextIsAutoFittedWithoutCrash() {
        Scene huge = new Scene(SceneType.TITLE, "Juda ".repeat(60) + "uzun sarlavha",
                List.of("subtitle ".repeat(40)), null, "n");
        Scene longWord = new Scene(SceneType.BULLETS, "Supercalifragilistic".repeat(5),
                List.of("x".repeat(120), "qisqa"), null, "n");
        Scene flow = new Scene(SceneType.FLOW, "Flow", List.of("1", "2", "3", "4", "5", "6"), null, "n");
        Scene code = new Scene(SceneType.CODE, "Kod", List.of(), "line\n".repeat(30), "n");
        for (Scene s : List.of(huge, longWord, flow, code)) {
            BufferedImage img = renderer.render(s, 1, 4);
            assertThat(img.getWidth()).isEqualTo(1080);
        }
    }

    private static int distinctColors(BufferedImage img) {
        Set<Integer> colors = new HashSet<>();
        for (int y = 0; y < img.getHeight(); y += 7) {
            for (int x = 0; x < img.getWidth(); x += 7) {
                colors.add(img.getRGB(x, y));
            }
        }
        return colors.size();
    }
}
