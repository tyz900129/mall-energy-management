package com.wanyuecity.energy.merchantpower.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wanyuecity.energy.core.ApiResponse;
import com.wanyuecity.energy.merchantpower.service.MerchantPowerDeviceService;
import com.wanyuecity.energy.merchantpower.service.MerchantPowerExcelService;
import com.wanyuecity.energy.merchantpower.service.dto.ArchiveRequest;
import com.wanyuecity.energy.merchantpower.service.dto.MerchantContactRequest;
import com.wanyuecity.energy.merchantpower.service.dto.MerchantOption;
import com.wanyuecity.energy.merchantpower.service.dto.PowerDeviceImportResult;
import com.wanyuecity.energy.merchantpower.service.dto.PowerDeviceRequest;
import com.wanyuecity.energy.merchantpower.service.dto.PowerDeviceView;
import com.wanyuecity.energy.merchantpower.service.dto.StallOption;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/merchant-power")
@RequiredArgsConstructor
public class MerchantPowerDeviceController {

    private final MerchantPowerDeviceService deviceService;
    private final MerchantPowerExcelService excelService;

    @GetMapping("/devices")
    public ApiResponse<Page<PowerDeviceView>> page(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long merchantId,
            @RequestParam(required = false) Long stallId,
            @RequestParam(required = false) String deviceType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean dueSoon,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResponse.ok(deviceService.page(keyword, merchantId, stallId, deviceType, status, dueSoon, pageNum, pageSize));
    }

    @GetMapping("/devices/{id}")
    public ApiResponse<PowerDeviceView> detail(@PathVariable Long id) {
        return ApiResponse.ok(deviceService.detail(id));
    }

    @PostMapping("/devices")
    public ApiResponse<Long> create(@Valid @RequestBody PowerDeviceRequest request) {
        return ApiResponse.ok(deviceService.create(request));
    }

    @PutMapping("/devices/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody PowerDeviceRequest request) {
        deviceService.update(id, request);
        return ApiResponse.ok();
    }

    @PostMapping("/devices/{id}/archive")
    public ApiResponse<Void> archive(@PathVariable Long id, @RequestBody(required = false) ArchiveRequest request) {
        deviceService.archive(id, request == null ? null : request.getReason());
        return ApiResponse.ok();
    }

    @GetMapping("/devices/export")
    public void export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long merchantId,
            @RequestParam(required = false) Long stallId,
            @RequestParam(required = false) String deviceType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean dueSoon,
            HttpServletResponse response) throws IOException {
        excelService.export(response, keyword, merchantId, stallId, deviceType, status, dueSoon);
    }

    @GetMapping("/devices/import-template")
    public void template(HttpServletResponse response) throws IOException {
        excelService.template(response);
    }

    @PostMapping("/devices/import")
    public ApiResponse<PowerDeviceImportResult> importExcel(@RequestParam("file") MultipartFile file) throws IOException {
        return ApiResponse.ok(excelService.importFile(file));
    }

    @GetMapping("/merchants")
    public ApiResponse<List<MerchantOption>> merchants(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(deviceService.merchantOptions(keyword));
    }

    @GetMapping("/stalls")
    public ApiResponse<List<StallOption>> stalls(@RequestParam Long merchantId) {
        return ApiResponse.ok(deviceService.stallOptions(merchantId));
    }

    @PatchMapping("/merchants/{merchantId}/contact")
    public ApiResponse<Void> updateContact(@PathVariable Long merchantId,
                                           @Valid @RequestBody MerchantContactRequest request) {
        deviceService.updateContact(merchantId, request);
        return ApiResponse.ok();
    }
}
