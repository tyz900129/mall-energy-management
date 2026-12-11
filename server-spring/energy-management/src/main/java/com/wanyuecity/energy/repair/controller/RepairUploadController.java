package com.wanyuecity.energy.repair.controller;

import com.wanyuecity.energy.repair.service.RepairAttachmentService;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 报修扫码提交页的图片上传。公开访问：返回体为 {@code {"url": "..."}}，
 * 与前端 {@code RepairSubmit.vue} 的 {@code res.url} 消费方式一致。
 */
@RestController
@RequestMapping("/api/v1")
public class RepairUploadController {

    private final RepairAttachmentService service;

    public RepairUploadController(RepairAttachmentService service) {
        this.service = service;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> upload(@RequestParam(required = false) String fieldCode,
                                      @RequestPart("file") MultipartFile file) {
        return service.upload(fieldCode, file);
    }

    /** 教学视频上传（配置页使用）。 */
    @PostMapping(value = "/repair/config/video-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public Map<String, Object> uploadVideo(@RequestPart("file") MultipartFile file) {
        return service.uploadVideo(file);
    }

    /** 教学视频播放（公开）。 */
    @GetMapping("/repair/videos/{id}")
    public ResponseEntity<Resource> video(@PathVariable Long id) {
        RepairAttachmentService.ResourceContent content = service.readVideo(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.mediaType()))
                .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePrivate().immutable())
                .body(content.resource());
    }

    @GetMapping("/repair/attachments/{id}")
    public ResponseEntity<Resource> image(@PathVariable Long id) {
        RepairAttachmentService.ResourceContent content = service.read(id);
        return ResponseEntity.ok()
                .contentType("image/png".equals(content.mediaType())
                        ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePrivate().immutable())
                .body(content.resource());
    }
}
