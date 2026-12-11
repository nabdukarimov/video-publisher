package uz.devops.agent.media;

import java.nio.file.Path;

/** Tayyor video: fayl, davomiylik (s), hajm (bayt) va draftning ish papkasi. */
public record VideoResult(Path video, double durationSeconds, long sizeBytes, Path workDir) {
}
