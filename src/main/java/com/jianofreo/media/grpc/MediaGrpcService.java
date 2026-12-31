package com.jianofreo.media.grpc;

import com.jianofreo.media.dto.media.MediaResponse;
import com.jianofreo.media.exception.ApiException;
import com.jianofreo.media.service.MediaService;
import com.jianofreo.tweenly.media.v1.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** What job-service calls (src/main/proto/media.proto). The work itself is in {@link MediaService}, as for HTTP. */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaGrpcService extends MediaGrpc.MediaImplBase {

    private final MediaService mediaService;

    @Override
    public void getMedia(GetMediaRequest request, StreamObserver<MediaFile> answer) {
        reply(answer, () -> toMessage(mediaService.getMedia(request.getId())));
    }

    @Override
    public void merge(MergeRequest request, StreamObserver<MediaFile> answer) {
        reply(answer, () -> {
            // In protobuf a number that was not sent is 0
            if (request.getJobId() == 0 || request.getSourceMediaId() == 0 || request.getChunkPathsCount() == 0) {
                throw ApiException.badRequest("job_id, source_media_id and chunk_paths are required");
            }
            return toMessage(mediaService.merge(new com.jianofreo.media.dto.media.MergeRequest(
                    request.getJobId(), request.getSourceMediaId(), request.getChunkPathsList(),
                    request.hasOutputFileName() ? request.getOutputFileName() : null)));
        });
    }

    @Override
    public void deleteMedia(DeleteMediaRequest request, StreamObserver<DeleteMediaResponse> answer) {
        reply(answer, () -> {
            mediaService.deleteMedia(request.getId());
            return DeleteMediaResponse.getDefaultInstance();
        });
    }

    @Override
    public void deleteWorkdir(DeleteWorkdirRequest request, StreamObserver<DeleteWorkdirResponse> answer) {
        reply(answer, () -> {
            if (request.getJobId() == 0) {
                throw ApiException.badRequest("job_id is required");
            }
            mediaService.deleteWorkdir(request.getJobId());
            return DeleteWorkdirResponse.getDefaultInstance();
        });
    }

    private static <T> void reply(StreamObserver<T> answer, Supplier<T> work) {
        T result;
        try {
            result = work.get();
        } catch (ApiException e) {
            answer.onError(statusOf(e).withDescription(e.getMessage()).asRuntimeException());
            return;
        } catch (RuntimeException e) {
            log.error("Unhandled error", e);
            answer.onError(Status.INTERNAL.withDescription("Internal server error").asRuntimeException());
            return;
        }
        answer.onNext(result);
        answer.onCompleted();
    }

    private static Status statusOf(ApiException e) {
        return switch (e.getStatus()) {
            case NOT_FOUND -> Status.NOT_FOUND;
            case BAD_REQUEST -> Status.INVALID_ARGUMENT;
            case UNPROCESSABLE_CONTENT -> Status.FAILED_PRECONDITION;
            default -> Status.INTERNAL;
        };
    }

    private static MediaFile toMessage(MediaResponse media) {
        MediaFile.Builder message = MediaFile.newBuilder().setId(media.getId());
        ifKnown(media.getKind(), message::setKind);
        ifKnown(media.getFileName(), message::setFileName);
        ifKnown(media.getPath(), message::setPath);
        ifKnown(media.getSizeBytes(), message::setSizeBytes);
        ifKnown(media.getFps(), message::setFps);
        ifKnown(media.getFpsValue(), message::setFpsValue);
        ifKnown(media.getWidth(), message::setWidth);
        ifKnown(media.getHeight(), message::setHeight);
        ifKnown(media.getFrameCount(), message::setFrameCount);
        ifKnown(media.getDurationMs(), message::setDurationMs);
        ifKnown(media.getHasAudio(), message::setHasAudio);
        return message.build();
    }

    /** Protobuf doesn't accept null: a value we don't know is left out. */
    private static <T> void ifKnown(T value, Consumer<T> set) {
        if (value != null) {
            set.accept(value);
        }
    }
}
