package uz.devops.agent.pipeline;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import uz.devops.agent.config.AgentProperties;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.content.ContentValidator;
import uz.devops.agent.media.VideoResult;
import uz.devops.agent.media.VideoService;

/** {@code agent.sample-file} berilsa, bot'siz sample JSON'dan final.mp4 yasaydi. */
@Component
@ConditionalOnExpression("!'${agent.sample-file:}'.isBlank()")
public class SampleRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleRunner.class);

    private final AgentProperties props;
    private final ObjectMapper mapper;
    private final ContentValidator validator;
    private final VideoService videoService;

    public SampleRunner(AgentProperties props, ObjectMapper mapper, ContentValidator validator,
                        VideoService videoService) {
        this.props = props;
        this.mapper = mapper;
        this.validator = validator;
        this.videoService = videoService;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Path file = Path.of(props.sampleFile());
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("Sample fayl topilmadi: " + file.toAbsolutePath());
        }
        ContentPackage pkg = mapper.readValue(file.toFile(), ContentPackage.class);
        List<String> errors = validator.validate(pkg);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Sample validatsiyadan o'tmadi: " + String.join("; ", errors));
        }
        String id = "sample-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        log.info("Sample video yasalmoqda: {} ({} sahna) → {}", file, pkg.scenes().size(), id);
        VideoResult result = videoService.render(pkg, id);
        log.info("✅ Sample video: {} ({} s)", result.video().toAbsolutePath(), Math.round(result.durationSeconds()));
    }
}
