package com.wanyuecity.energy.repair.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.wanyuecity.energy.core.BizException;
import com.wanyuecity.energy.verification.entity.Attachment;
import com.wanyuecity.energy.verification.mapper.AttachmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 报修图片上传：复用 {@code attachment} 表与既有本地存储约定（同 verification 模块），
 * 落盘到 ${energy.upload.base-dir}/yyyy-MM-dd/repair/，返回可直接用于 img 的 URL。
 */
@Service
@RequiredArgsConstructor
public class RepairAttachmentService {

    private static final long MAX_BYTES = 10 * 1024 * 1024L;
    private static final Set<String> ALLOWED_MIME = Set.of("image/jpeg", "image/png");
    private static final long MAX_VIDEO_BYTES = 200L * 1024 * 1024;
    private static final Set<String> ALLOWED_VIDEO = Set.of("video/mp4", "video/webm", "video/quicktime");
    private static final String BUSINESS_TYPE = "REPAIR";
    private static final String VIDEO_BUSINESS_TYPE = "REPAIR_VIDEO";

    private final AttachmentMapper attachmentMapper;

    @Value("${energy.upload.base-dir}")
    private String baseDir;

    public Map<String, Object> upload(String fieldCode, MultipartFile file) {
        if (fieldCode == null || !"repair".equalsIgnoreCase(fieldCode.trim())) {
            throw BizException.badRequest("unsupported fieldCode: " + fieldCode);
        }
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("image file is required");
        }
        if (file.getSize() > MAX_BYTES) {
            throw BizException.badRequest("image exceeds 10MB");
        }
        String mime = Optional.ofNullable(file.getContentType()).orElse("");
        if (!ALLOWED_MIME.contains(mime)) {
            throw BizException.badRequest("only JPEG and PNG images are allowed");
        }
        try {
            byte[] bytes = file.getBytes();
            String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            String ext = "image/png".equals(mime) ? ".png" : ".jpg";
            Path root = Path.of(baseDir).toAbsolutePath().normalize();
            Path dir = root.resolve(LocalDate.now().toString()).resolve("repair").normalize();
            if (!dir.startsWith(root)) {
                throw BizException.badRequest("invalid storage path");
            }
            Files.createDirectories(dir);
            String stored = UUID.randomUUID() + ext;
            Path target = dir.resolve(stored);
            Files.write(target, bytes);
            Attachment a = new Attachment();
            a.setBusinessType(BUSINESS_TYPE);
            a.setBusinessId(0L);
            a.setFileType("IMAGE");
            a.setFileName(safeName(file.getOriginalFilename(), stored));
            a.setStorageProvider("LOCAL");
            a.setStoragePath(root.relativize(target).toString());
            a.setFileSize(file.getSize());
            a.setMimeType(mime);
            a.setSha256(sha);
            a.setPhotoType(BUSINESS_TYPE);
            a.setUploadedAt(LocalDateTime.now());
            attachmentMapper.insert(a);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("url", "/api/v1/repair/attachments/" + a.getId());
            return body;
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new BizException("failed to store image: " + e.getClass().getSimpleName());
        }
    }

    /** 教学视频上传：落盘到 upload/yyyy-MM-dd/repair-video/，返回可直接播放的 URL。 */
    public Map<String, Object> uploadVideo(MultipartFile file) {
        if (file == null || file.isEmpty()) throw BizException.badRequest("请选择视频文件");
        if (file.getSize() > MAX_VIDEO_BYTES) throw BizException.badRequest("视频不能超过 200MB");
        String mime = Optional.ofNullable(file.getContentType()).orElse("");
        if (!ALLOWED_VIDEO.contains(mime)) throw BizException.badRequest("仅支持 MP4 / WebM / MOV 视频");
        try {
            byte[] bytes = file.getBytes();
            String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            String ext = mime.equals("video/webm") ? ".webm" : mime.equals("video/quicktime") ? ".mov" : ".mp4";
            Path root = Path.of(baseDir).toAbsolutePath().normalize();
            // 同一文件重复上传时按 sha256 直接复用，避免重复落盘
            Attachment existed = attachmentMapper.selectOne(new QueryWrapper<Attachment>()
                    .eq("file_type", "VIDEO")
                    .eq("sha256", sha)
                    .last("limit 1"));
            if (existed != null && Files.isRegularFile(root.resolve(existed.getStoragePath()).normalize())) {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("url", "/api/v1/repair/videos/" + existed.getId());
                return body;
            }
            Path dir = root.resolve(LocalDate.now().toString()).resolve("repair-video").normalize();
            if (!dir.startsWith(root)) throw BizException.badRequest("invalid storage path");
            Files.createDirectories(dir);
            String stored = UUID.randomUUID() + ext;
            Path target = dir.resolve(stored);
            Files.write(target, bytes);
            Attachment a = new Attachment();
            a.setBusinessType(VIDEO_BUSINESS_TYPE);
            a.setBusinessId(0L);
            a.setFileType("VIDEO");
            a.setFileName(safeName(file.getOriginalFilename(), stored));
            a.setStorageProvider("LOCAL");
            a.setStoragePath(root.relativize(target).toString());
            a.setFileSize(file.getSize());
            a.setMimeType(mime);
            a.setSha256(sha);
            a.setPhotoType(VIDEO_BUSINESS_TYPE);
            a.setUploadedAt(LocalDateTime.now());
            attachmentMapper.insert(a);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("url", "/api/v1/repair/videos/" + a.getId());
            return body;
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new BizException("failed to store video: " + e.getClass().getSimpleName());
        }
    }

    /** 已上传教学视频列表，供配置页下拉选择。 */
    public List<Map<String, Object>> listVideos() {
        List<Attachment> list = attachmentMapper.selectList(new QueryWrapper<Attachment>()
                .eq("file_type", "VIDEO")
                .orderByDesc("id"));
        List<Map<String, Object>> result = new ArrayList<>(list.size());
        for (Attachment a : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("fileName", a.getFileName());
            m.put("fileSize", a.getFileSize());
            m.put("uploadedAt", a.getUploadedAt());
            m.put("url", "/api/v1/repair/videos/" + a.getId());
            result.add(m);
        }
        return result;
    }

    public ResourceContent readVideo(Long id) {
        Attachment a = attachmentMapper.selectById(id);
        if (a == null || !VIDEO_BUSINESS_TYPE.equals(a.getBusinessType())) {
            throw BizException.notFound("video not found");
        }
        Path root = Path.of(baseDir).toAbsolutePath().normalize();
        Path file = root.resolve(a.getStoragePath()).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            throw BizException.notFound("video file not found");
        }
        return new ResourceContent(new FileSystemResource(file),
                a.getMimeType() == null ? "video/mp4" : a.getMimeType());
    }

    public ResourceContent read(Long id) {
        Attachment a = attachmentMapper.selectById(id);
        if (a == null || !BUSINESS_TYPE.equals(a.getBusinessType())) {
            throw BizException.notFound("attachment not found");
        }
        Path root = Path.of(baseDir).toAbsolutePath().normalize();
        Path file = root.resolve(a.getStoragePath()).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            throw BizException.notFound("attachment file not found");
        }
        return new ResourceContent(new FileSystemResource(file),
                "image/png".equals(a.getMimeType()) ? "image/png" : "image/jpeg");
    }

    private String safeName(String name, String fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        return Path.of(name).getFileName().toString();
    }

    public record ResourceContent(Resource resource, String mediaType) {}
}
