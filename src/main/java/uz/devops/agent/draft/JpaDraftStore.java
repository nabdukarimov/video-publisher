package uz.devops.agent.draft;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.springframework.transaction.annotation.Transactional;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.publish.PublishResult;

/** PostgreSQL'dagi {@code drafts} jadvali orqali saqlash (DB_URL berilganda). */
public class JpaDraftStore implements DraftStore {

    private static final TypeReference<LinkedHashMap<String, PublishResult>> RESULTS = new TypeReference<>() {
    };

    private final DraftRepository repository;
    private final ObjectMapper mapper;

    public JpaDraftStore(DraftRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public Draft save(Draft draft) {
        DraftEntity entity = repository.findById(draft.id()).orElseGet(() -> new DraftEntity(draft.id()));
        copy(draft, entity);
        repository.save(entity);
        return draft;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Draft> find(String id) {
        return id == null ? Optional.empty() : repository.findById(id).map(this::toDraft);
    }

    @Override
    @Transactional
    public Optional<Draft> update(String id, UnaryOperator<Draft> change) {
        return repository.findForUpdate(id).map(entity -> {
            Draft changed = change.apply(toDraft(entity));
            copy(changed, entity);
            return changed;
        });
    }

    @Override
    @Transactional
    public Optional<Draft> transition(String id, Set<DraftStatus> from, UnaryOperator<Draft> change) {
        return repository.findForUpdate(id)
                .filter(entity -> from.contains(entity.getStatus()))
                .map(entity -> {
                    Draft changed = change.apply(toDraft(entity));
                    copy(changed, entity);
                    return changed;
                });
    }

    @Override
    @Transactional(readOnly = true)
    public List<Draft> findByStatus(Set<DraftStatus> statuses) {
        return repository.findByStatusInOrderByCreatedAt(statuses).stream().map(this::toDraft).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Draft> findDue(Instant now) {
        return repository.findByStatusAndPublishAtLessThanEqualOrderByPublishAt(DraftStatus.SCHEDULED, now).stream()
                .map(this::toDraft).toList();
    }

    private void copy(Draft d, DraftEntity e) {
        e.setTopic(d.topic());
        e.setStatus(d.status());
        e.setContentJson(d.content() == null ? null : write(d.content()));
        e.setVideoPath(d.video() == null ? null : d.video().toString());
        e.setVideoSeconds(d.videoSeconds());
        e.setError(d.error());
        e.setReviewMessageId(d.reviewMessageId());
        e.setResultsJson(d.results().isEmpty() ? null : write(d.results()));
        e.setPublishAt(d.publishAt());
        e.setCreatedAt(d.createdAt());
        e.setUpdatedAt(d.updatedAt());
    }

    private Draft toDraft(DraftEntity e) {
        try {
            ContentPackage content = e.getContentJson() == null ? null
                    : mapper.readValue(e.getContentJson(), ContentPackage.class);
            LinkedHashMap<String, PublishResult> results = e.getResultsJson() == null ? new LinkedHashMap<>()
                    : mapper.readValue(e.getResultsJson(), RESULTS);
            return new Draft(e.getId(), e.getTopic(), e.getStatus(), content,
                    e.getVideoPath() == null ? null : Path.of(e.getVideoPath()), e.getVideoSeconds(), e.getError(),
                    e.getReviewMessageId(), results, e.getPublishAt(), e.getCreatedAt(), e.getUpdatedAt());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Draft " + e.getId() + " JSON'i o'qilmadi: " + ex.getOriginalMessage(), ex);
        }
    }

    private String write(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON yozilmadi", ex);
        }
    }
}
