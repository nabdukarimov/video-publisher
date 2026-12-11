package uz.devops.agent.draft;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Component;

/** Xotiradagi saqlash (restart'da yo'qoladi). Bosqich 7'da PostgreSQL bilan almashtiriladi. */
@Component
public class InMemoryDraftStore implements DraftStore {

    private final Map<String, Draft> drafts = new ConcurrentHashMap<>();

    @Override
    public Draft save(Draft draft) {
        drafts.put(draft.id(), draft);
        return draft;
    }

    @Override
    public Optional<Draft> find(String id) {
        return Optional.ofNullable(id == null ? null : drafts.get(id));
    }

    @Override
    public Optional<Draft> update(String id, UnaryOperator<Draft> change) {
        return Optional.ofNullable(drafts.computeIfPresent(id, (k, d) -> change.apply(d)));
    }

    @Override
    public Optional<Draft> transition(String id, Set<DraftStatus> from, UnaryOperator<Draft> change) {
        boolean[] changed = {false};
        Draft result = drafts.computeIfPresent(id, (k, d) -> {
            if (!from.contains(d.status())) {
                return d;
            }
            changed[0] = true;
            return change.apply(d);
        });
        return changed[0] ? Optional.of(result) : Optional.empty();
    }
}
