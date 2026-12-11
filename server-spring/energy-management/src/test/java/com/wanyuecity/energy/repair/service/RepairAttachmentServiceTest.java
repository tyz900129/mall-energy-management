package com.wanyuecity.energy.repair.service;

import com.wanyuecity.energy.core.BizException;
import com.wanyuecity.energy.verification.entity.Attachment;
import com.wanyuecity.energy.verification.mapper.AttachmentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RepairAttachmentServiceTest {

    @TempDir
    Path tempDir;

    private RepairAttachmentService service;

    @BeforeEach
    void setUp() {
        AttachmentMapper mapper = mock(AttachmentMapper.class);
        when(mapper.insert(any(Attachment.class))).thenAnswer(invocation -> {
            Attachment a = invocation.getArgument(0);
            a.setId(7L);
            return 1;
        });
        service = new RepairAttachmentService(mapper);
        ReflectionTestUtils.setField(service, "baseDir", tempDir.toString());
    }

    @Test
    void uploadsJpegAndReturnsUrl() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[]{1, 2, 3});
        Map<String, Object> body = service.upload("repair", file);
        assertEquals("/api/v1/repair/attachments/7", body.get("url"));
        try (var walk = Files.walk(tempDir)) {
            assertTrue(walk.anyMatch(p -> p.getFileName().toString().endsWith(".jpg")),
                    "image should be stored under base-dir/date/repair");
        }
    }

    @Test
    void rejectsUnsupportedFieldCode() {
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[]{1});
        assertThrows(BizException.class, () -> service.upload("powerCheck", file));
        assertThrows(BizException.class, () -> service.upload(null, file));
    }

    @Test
    void rejectsOversizedImage() {
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", big);
        BizException ex = assertThrows(BizException.class, () -> service.upload("repair", file));
        assertTrue(ex.getMessage().contains("10MB"));
    }

    @Test
    void rejectsNonImageMime() {
        MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[]{1});
        BizException ex = assertThrows(BizException.class, () -> service.upload("repair", file));
        assertTrue(ex.getMessage().contains("JPEG"));
    }
}
