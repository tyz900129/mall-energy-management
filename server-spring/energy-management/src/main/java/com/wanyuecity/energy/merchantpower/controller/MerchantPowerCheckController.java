package com.wanyuecity.energy.merchantpower.controller;

import com.wanyuecity.energy.core.ApiResponse;
import com.wanyuecity.energy.merchantpower.service.MerchantPowerCheckService;
import com.wanyuecity.energy.merchantpower.service.dto.PowerCheckRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/** 商户用电扫码检查（H5）。 */
@RestController
@RequestMapping("/api/v1/merchant-power")
@RequiredArgsConstructor
public class MerchantPowerCheckController {

    private final MerchantPowerCheckService checkService;

    @GetMapping("/stalls/{token}/check-form")
    public ApiResponse<Map<String, Object>> checkForm(@PathVariable String token) {
        return ApiResponse.ok(checkService.checkForm(token));
    }

    @PostMapping("/stalls/{token}/checks")
    public ApiResponse<Map<String, Object>> submit(@PathVariable String token,
                                                   @RequestBody PowerCheckRequest request) {
        return ApiResponse.ok(checkService.submit(token, request));
    }

    @GetMapping("/checks/due-stalls")
    public ApiResponse<List<Map<String, Object>>> dueStalls(@RequestParam(required = false) Long planId) {
        return ApiResponse.ok(checkService.dueStalls(planId));
    }

    @PostMapping(value = "/stalls/{token}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> uploadPhoto(@PathVariable String token,
                                                        @RequestParam(defaultValue = "powerCheck") String fieldCode,
                                                        @RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(checkService.uploadPhoto(token, fieldCode, file));
    }
}
