package uz.devops.agent.pipeline;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import uz.devops.agent.draft.Draft;
import uz.devops.agent.draft.DraftStore;

/** Har daqiqada vaqti kelgan rejadagi mavzularni generatsiyaga yuboradi (bot ishlayotgan rejimda). */
@Component
@ConditionalOnExpression("'${agent.sample-file:}'.isBlank() && !'${agent.telegram.bot-token:}'.isBlank()")
public class PlanScheduler {

    private static final Logger log = LoggerFactory.getLogger(PlanScheduler.class);

    private final DraftStore drafts;
    private final ContentPipeline pipeline;

    public PlanScheduler(DraftStore drafts, ContentPipeline pipeline) {
        this.drafts = drafts;
        this.pipeline = pipeline;
    }

    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void tick() {
        for (Draft d : drafts.findDue(Instant.now())) {
            try {
                if (pipeline.startScheduled(d.id())) {
                    log.info("Rejadagi draft {} ({}) boshlandi", d.id(), d.topic());
                }
            } catch (Exception e) {
                log.error("Rejadagi draft {} boshlanmadi", d.id(), e);
            }
        }
    }
}
