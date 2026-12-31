package com.jianofreo.media.service;

import com.jianofreo.media.entity.MediaFile;
import com.jianofreo.media.entity.MediaKind;
import com.jianofreo.media.repository.MediaFileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ArchiverTest {

    @TempDir
    Path disk;

    private final MediaFileRepository files = mock(MediaFileRepository.class);
    private final ObjectStorage storage = mock(ObjectStorage.class);
    private final Archiver archiver = new Archiver(files, storage);

    @BeforeEach
    void r2IsOn() {
        when(storage.enabled()).thenReturn(true);
    }

    private MediaFile file(int id) throws IOException {
        MediaFile file = new MediaFile();
        file.setId(id);
        file.setKind(MediaKind.OUTPUT);
        file.setStoredPath(Files.writeString(disk.resolve(id + ".mp4"), "video").toString());
        return file;
    }

    @Test
    void theDiskCopyGoesOnlyAfterR2HasTheFile() throws IOException {
        MediaFile file = file(1);
        when(files.findReadyToMove(any())).thenReturn(List.of(file));
        when(files.moved(eq(1), startsWith("videos/1-"))).thenReturn(1);
        archiver.moveFinishedFiles();
        verify(storage).put(startsWith("videos/1-"), eq(Path.of(file.getStoredPath())));
        assertThat(Path.of(file.getStoredPath())).doesNotExist();
    }

    @Test
    void whenR2FailsTheFileStaysAndIsTriedAgain() throws IOException {
        MediaFile first = file(1), second = file(2);
        when(files.findReadyToMove(any())).thenReturn(List.of(first, second));
        when(files.moved(anyInt(), any())).thenReturn(1);
        doThrow(new RuntimeException("no answer")).when(storage).put(any(), any());
        archiver.moveFinishedFiles();
        assertThat(Path.of(first.getStoredPath())).exists();
        verify(files, never()).moved(anyInt(), any());
        verify(storage, times(1)).put(any(), any()); // the second one waits too

        doNothing().when(storage).put(any(), any());
        archiver.moveFinishedFiles();
        assertThat(Path.of(first.getStoredPath())).doesNotExist();
        assertThat(Path.of(second.getStoredPath())).doesNotExist();
    }

    @Test
    void aFileDeletedWhileItWasCopiedIsNotLeftInR2() throws IOException {
        MediaFile file = file(1);
        when(files.findReadyToMove(any())).thenReturn(List.of(file));
        when(files.moved(anyInt(), any())).thenReturn(0);
        archiver.moveFinishedFiles();
        verify(storage).delete(startsWith("videos/1-"));
    }

    @Test
    void aMissingFileDoesNotBlockTheOthers() throws IOException {
        MediaFile gone = file(1), there = file(2);
        Files.delete(Path.of(gone.getStoredPath()));
        when(files.findReadyToMove(any())).thenReturn(List.of(gone, there));
        when(files.moved(anyInt(), any())).thenReturn(1);
        archiver.moveFinishedFiles();
        verify(files).giveUpMoving(1);
        verify(storage).put(startsWith("videos/2-"), any());
    }

    @Test
    void withoutR2NothingMoves() {
        when(storage.enabled()).thenReturn(false);
        archiver.moveFinishedFiles();
        archiver.deleteForgottenFiles();
        verifyNoInteractions(files);
    }

    @Test
    void aDeleteThatFailedIsFinishedLater() throws IOException {
        MediaFile file = file(1);
        file.setObjectKey("videos/1-x.mp4");
        when(files.findTop20ByDeletedAtNotNullOrderByIdAsc()).thenReturn(List.of(file));
        doThrow(new RuntimeException("no answer")).doNothing().when(storage).delete("videos/1-x.mp4");
        archiver.deleteForgottenFiles();
        verify(files, never()).delete(any(MediaFile.class));
        archiver.deleteForgottenFiles();
        verify(files).delete(file);
    }
}
