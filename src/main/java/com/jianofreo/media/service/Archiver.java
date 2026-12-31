package com.jianofreo.media.service;

import com.jianofreo.media.entity.MediaFile;
import com.jianofreo.media.repository.MediaFileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Moves finished videos from the disk to R2. A file leaves the disk only after R2 has it, so when R2 doesn't answer
 * nothing is lost: the file stays, can still be watched, and is tried again a little later.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Archiver {

    /** No video takes this long. After it, an upload whose video failed or was cancelled can move too. */
    private static final Duration UNUSED_AFTER = Duration.ofHours(24);

    private final MediaFileRepository files;
    private final ObjectStorage storage;

    @Scheduled(fixedDelay = 15_000, initialDelay = 15_000)
    public void moveFinishedFiles() {
        if (!storage.enabled()) {
            return;
        }
        for (MediaFile file : files.findReadyToMove(Instant.now().minus(UNUSED_AFTER))) {
            try {
                move(file);
            } catch (IOException | RuntimeException e) {
                log.warn("media_not_moved id={} error={} (it stays on the disk and is tried again)", file.getId(), e.getMessage());
                return; // R2 is probably unreachable: don't try all the others right now
            }
        }
    }

    /** Files R2 could not delete when their owner did. */
    @Scheduled(fixedDelay = 10, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void deleteForgottenFiles() {
        if (!storage.enabled()) {
            return;
        }
        for (MediaFile file : files.findTop20ByDeletedAtNotNullOrderByIdAsc()) {
            try {
                storage.delete(file.getObjectKey());
                files.delete(file);
            } catch (RuntimeException e) {
                log.warn("media_not_deleted id={} error={}", file.getId(), e.getMessage());
                return;
            }
        }
    }

    private void move(MediaFile file) throws IOException {
        Path path = Path.of(file.getStoredPath());
        if (!Files.isRegularFile(path)) {
            files.giveUpMoving(file.getId()); // someone removed it by hand: there is nothing to move, ever
            log.warn("media_missing id={} path={}", file.getId(), path);
            return;
        }
        String key = "videos/" + file.getId() + "-" + UUID.randomUUID() + ".mp4";
        storage.put(key, path);
        if (files.moved(file.getId(), key) == 0) {
            storage.delete(key); // deleted by its owner while it was being copied
            return;
        }
        Files.deleteIfExists(path);
        log.info("media_moved id={} bytes={}", file.getId(), file.getSizeBytes());
    }
}
