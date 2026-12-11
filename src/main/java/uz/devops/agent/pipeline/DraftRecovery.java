package uz.devops.agent.pipeline;

import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import uz.devops.agent.draft.Draft;
import uz.devops.agent.draft.DraftStatus;
import uz.devops.agent.draft.DraftStore;

/**
 * DB bilan draftlar restart'dan omon qoladi, lekin GENERATING/PUBLISHING ishini bajarayotgan thread yo'qolgan.
 * Ularni FAILED qilamiz: admin "🔄 Qayta" bilan qaytadan boshlashi mumkin.
 */
@Component
public class DraftRecovery implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DraftRecovery.class);
    static final String REASON = "ilova qayta ishga tushdi, jarayon to'xtab qoldi";

    private final DraftStore drafts;

    public DraftRecovery(DraftStore drafts) {
        this.drafts = drafts;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (Draft d : drafts.findByStatus(Set.of(DraftStatus.GENERATING, DraftStatus.PUBLISHING))) {
            drafts.transition(d.id(), Set.of(DraftStatus.GENERATING, DraftStatus.PUBLISHING),
                    x -> x.withStatus(DraftStatus.FAILED).withError(REASON));
            log.warn("Draft {} ({}) {} holatida qolgan edi → FAILED", d.id(), d.topic(), d.status());
        }
    }
}
