package uz.devops.agent.draft;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/** Xotiradagi saqlash (restart'da yo'qoladi): DB_URL berilmaganda ishlatiladi. */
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

    @Override
    public List<Draft> findByStatus(Set<DraftStatus> statuses) {
        return drafts.values().stream()
                .filter(d -> statuses.contains(d.status()))
                .sorted(Comparator.comparing(Draft::createdAt))
                .toList();
    }

    @Override
    public List<Draft> findDue(Instant now) {
        return drafts.values().stream()
                .filter(d -> d.status() == DraftStatus.SCHEDULED && d.publishAt() != null && !d.publishAt().isAfter(now))
                .sorted(Comparator.comparing(Draft::publishAt))
                .toList();
    }
}
