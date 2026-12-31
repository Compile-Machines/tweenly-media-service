package com.jianofreo.media.grpc;

import com.jianofreo.media.dto.media.MediaResponse;
import com.jianofreo.media.exception.ApiException;
import com.jianofreo.media.service.MediaService;
import com.jianofreo.tweenly.media.v1.*;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Real gRPC calls, without a network, on a fake MediaService. */
class MediaGrpcServiceTest {

    private final MediaService mediaService = mock(MediaService.class);
    private Server server;
    private ManagedChannel channel;
    private MediaGrpc.MediaBlockingStub media;

    @BeforeEach
    void start() throws IOException {
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor().addService(new MediaGrpcService(mediaService)).build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        media = MediaGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void stop() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    private static final GetMediaRequest FIVE = GetMediaRequest.newBuilder().setId(5).build();

    @Test
    void sendsEveryField() {
        when(mediaService.getMedia(5)).thenReturn(new MediaResponse(5, "SOURCE", "clip.mp4", "/data/uploads/a.mp4",
                5_000_000_000L, "30000/1001", 29.97, 1280, 720, 48, 1601L, false, Instant.now()));

        assertThat(media.getMedia(FIVE)).isEqualTo(MediaFile.newBuilder().setId(5).setKind("SOURCE").setFileName("clip.mp4")
                .setPath("/data/uploads/a.mp4").setSizeBytes(5_000_000_000L).setFps("30000/1001").setFpsValue(29.97)
                .setWidth(1280).setHeight(720).setFrameCount(48).setDurationMs(1601).setHasAudio(false).build());
    }

    @Test
    void whatIsNotKnownIsLeftOut() {
        when(mediaService.getMedia(5)).thenReturn(new MediaResponse(5, null, null, null, null, null, null, null, null, null, null, null, null));

        MediaFile file = media.getMedia(FIVE);
        assertThat(file.hasDurationMs()).isFalse();
        assertThat(file.hasFileName()).isFalse();
        assertThat(file.hasHasAudio()).isFalse();
    }

    @Test
    void mergePassesTheChunksInOrder() {
        when(mediaService.merge(any())).thenReturn(new MediaResponse(9, "OUTPUT", "clip_4x.mp4", "/o", 1L, "24/1", 24.0, 2, 2, 2, 83L, true, null));

        MediaFile file = media.merge(MergeRequest.newBuilder().setJobId(7).setSourceMediaId(5)
                .addChunkPaths("/b").addChunkPaths("/a").build());

        assertThat(file.getId()).isEqualTo(9);
        verify(mediaService).merge(new com.jianofreo.media.dto.media.MergeRequest(7, 5, List.of("/b", "/a"), null));
    }

    @Test
    void mergeWithoutChunksIsRefused() {
        assertFails(Status.Code.INVALID_ARGUMENT, "chunk_paths",
                () -> media.merge(MergeRequest.newBuilder().setJobId(7).setSourceMediaId(5).build()));
        verifyNoInteractions(mediaService);
    }

    @Test
    void deletes() {
        media.deleteMedia(DeleteMediaRequest.newBuilder().setId(5).build());
        media.deleteWorkdir(DeleteWorkdirRequest.newBuilder().setJobId(7).build());
        verify(mediaService).deleteMedia(5);
        verify(mediaService).deleteWorkdir(7);
    }

    @Test
    void deletingAWorkdirWithoutAJobIsRefused() {
        assertFails(Status.Code.INVALID_ARGUMENT, "job_id", () -> media.deleteWorkdir(DeleteWorkdirRequest.getDefaultInstance()));
        verifyNoInteractions(mediaService);
    }

    @Test
    void errorsKeepTheirMeaning() {
        when(mediaService.getMedia(5)).thenThrow(ApiException.notFound("Media 5 not found"),
                ApiException.badRequest("bad"), new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "nothing to merge"),
                new IllegalStateException("secret path"));

        assertFails(Status.Code.NOT_FOUND, "Media 5 not found", () -> media.getMedia(FIVE));
        assertFails(Status.Code.INVALID_ARGUMENT, "bad", () -> media.getMedia(FIVE));
        assertFails(Status.Code.FAILED_PRECONDITION, "nothing to merge", () -> media.getMedia(FIVE));
        assertFails(Status.Code.INTERNAL, "Internal server error", () -> media.getMedia(FIVE));
    }

    private static void assertFails(Status.Code code, String message, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        StatusRuntimeException error = catchThrowableOfType(StatusRuntimeException.class, call);
        assertThat(error.getStatus().getCode()).isEqualTo(code);
        assertThat(error.getStatus().getDescription()).contains(message).doesNotContain("secret");
    }
}
