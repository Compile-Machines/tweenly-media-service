package com.jianofreo.media.service;

import com.jianofreo.media.config.R2Properties;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ObjectStorageTest {

    @Test
    void aLinkIsTemporaryAndNamesTheDownload() {
        ObjectStorage storage = new ObjectStorage(new R2Properties("https://abc.r2.cloudflarestorage.com", "tweenly", "id", "very-secret"));
        URI link = storage.link("videos/1-x.mp4", "attachment; filename=\"my clip_4x.mp4\"");
        assertThat(link.toString()).startsWith("https://abc.r2.cloudflarestorage.com/tweenly/videos/1-x.mp4?")
                .contains("X-Amz-Expires=21600", "X-Amz-Signature=", "response-content-disposition=attachment").doesNotContain("very-secret");
    }

    @Test
    void offWithoutSettingsAndNeverHalfOn() {
        assertThat(new ObjectStorage(new R2Properties("", "", "", "")).enabled()).isFalse();
        assertThatThrownBy(() -> new ObjectStorage(new R2Properties("https://x", "b", "", "")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("all four");
    }
}
