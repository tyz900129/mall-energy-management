package com.wanyuecity.energy.repair.controller;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.wanyuecity.energy.core.ApiResponse;
import com.wanyuecity.energy.core.BizException;
import com.wanyuecity.energy.repair.entity.RepairCustomLocation;
import com.wanyuecity.energy.repair.entity.RepairKeywordDict;
import com.wanyuecity.energy.repair.entity.RepairVideoRule;
import com.wanyuecity.energy.repair.service.RepairConfigService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 报修配置管理：教学视频规则、关键词词典、自定义位置。 */
@RestController
@RequestMapping("/api/v1/repair/config")
@RequiredArgsConstructor
public class RepairConfigController {

    private final RepairConfigService service;

    @Value("${energy.public-base-url:https://direct.apperload.com:8443}")
    private String publicBaseUrl;

    // ============ 教学视频规则 ============

    @GetMapping("/video-rules")
    @PreAuthorize("hasAuthority('repair.config.view')")
    public ApiResponse<List<RepairVideoRule>> listVideoRules() {
        return ApiResponse.ok(service.listVideoRules());
    }

    @PostMapping("/video-rules")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<RepairVideoRule> createVideoRule(@RequestBody RepairVideoRule rule) {
        rule.setId(null);
        return ApiResponse.ok(service.saveVideoRule(rule));
    }

    @PutMapping("/video-rules/{id}")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<RepairVideoRule> updateVideoRule(@PathVariable Long id, @RequestBody RepairVideoRule rule) {
        rule.setId(id);
        return ApiResponse.ok(service.saveVideoRule(rule));
    }

    @DeleteMapping("/video-rules/{id}")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<Void> deleteVideoRule(@PathVariable Long id) {
        service.deleteVideoRule(id);
        return ApiResponse.ok(null);
    }

    // ============ 关键词词典 ============

    @GetMapping("/keywords")
    @PreAuthorize("hasAuthority('repair.config.view')")
    public ApiResponse<List<RepairKeywordDict>> listKeywords() {
        return ApiResponse.ok(service.listKeywords());
    }

    @PostMapping("/keywords")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<RepairKeywordDict> createKeyword(@RequestBody RepairKeywordDict dict) {
        dict.setId(null);
        return ApiResponse.ok(service.saveKeyword(dict));
    }

    @PutMapping("/keywords/{id}")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<RepairKeywordDict> updateKeyword(@PathVariable Long id, @RequestBody RepairKeywordDict dict) {
        dict.setId(id);
        return ApiResponse.ok(service.saveKeyword(dict));
    }

    @DeleteMapping("/keywords/{id}")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<Void> deleteKeyword(@PathVariable Long id) {
        service.deleteKeyword(id);
        return ApiResponse.ok(null);
    }

    // ============ 报修入口二维码 ============

    /**
     * 生成免登录报修入口二维码 PNG。
     * 可带 stallId / deptId，扫码后提交页自动带入位置/部门。
     */
    @GetMapping("/entry-qr")
    @PreAuthorize("hasAuthority('repair.config.view')")
    public void entryQr(@RequestParam(required = false) Long stallId,
                        @RequestParam(required = false) Long deptId,
                        HttpServletResponse response) throws IOException {
        StringBuilder url = new StringBuilder(publicBaseUrl.replaceAll("/+$", "")).append("/repair/submit");
        List<String> params = new ArrayList<>();
        if (stallId != null) params.add("stallId=" + stallId);
        if (deptId != null) params.add("deptId=" + deptId);
        if (!params.isEmpty()) url.append("?").append(String.join("&", params));
        try {
            BitMatrix matrix = new QRCodeWriter().encode(url.toString(), BarcodeFormat.QR_CODE, 520, 520);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            response.setContentType("image/png");
            response.setHeader("Cache-Control", "no-store");
            response.getOutputStream().write(out.toByteArray());
        } catch (Exception e) {
            throw BizException.badRequest("入口二维码生成失败：" + e.getMessage());
        }
    }

    // ============ 自定义位置 ============

    @GetMapping("/locations")
    @PreAuthorize("hasAuthority('repair.config.view')")
    public ApiResponse<List<RepairCustomLocation>> listLocations() {
        return ApiResponse.ok(service.listLocations());
    }

    @PostMapping("/locations")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<RepairCustomLocation> createLocation(@RequestBody RepairCustomLocation location) {
        location.setId(null);
        return ApiResponse.ok(service.saveLocation(location));
    }

    @PutMapping("/locations/{id}")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<RepairCustomLocation> updateLocation(@PathVariable Long id, @RequestBody RepairCustomLocation location) {
        location.setId(id);
        return ApiResponse.ok(service.saveLocation(location));
    }

    @DeleteMapping("/locations/{id}")
    @PreAuthorize("hasAuthority('repair.config.manage')")
    public ApiResponse<Void> deleteLocation(@PathVariable Long id) {
        service.deleteLocation(id);
        return ApiResponse.ok(null);
    }
}
