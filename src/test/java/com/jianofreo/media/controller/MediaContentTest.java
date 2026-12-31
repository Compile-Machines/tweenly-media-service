package com.jianofreo.media.controller;

import com.jianofreo.media.entity.MediaFile;
import com.jianofreo.media.service.MediaService;
import com.jianofreo.media.service.ObjectStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MediaContentTest {

    private final MediaService media = mock(MediaService.class);
    private final ObjectStorage objects = mock(ObjectStorage.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new MediaController(media, objects)).build();

    @Test
    void aFileInR2IsARedirectAndOneOnTheDiskIsStreamed(@TempDir Path disk) throws Exception {
        MediaFile file = new MediaFile();
        file.setFileName("a.mp4");
        file.setStoredPath(Files.writeString(disk.resolve("a.mp4"), "0123456789").toString());
        when(media.findMedia(1)).thenReturn(file);
        mvc.perform(get("/media/1/content").header("Range", "bytes=2-4"))
                .andExpect(status().isPartialContent()).andExpect(content().string("234"));

        file.setObjectKey("videos/1-x.mp4");
        when(objects.link("videos/1-x.mp4", "attachment; filename=\"b.mp4\"")).thenReturn(URI.create("https://r2/link"));
        mvc.perform(get("/media/1/content").param("disposition", "attachment; filename=\"b.mp4\""))
                .andExpect(status().isFound()).andExpect(header().string("Location", "https://r2/link"));
    }
}
