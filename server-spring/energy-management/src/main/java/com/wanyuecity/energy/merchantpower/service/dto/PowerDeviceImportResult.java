package com.wanyuecity.energy.merchantpower.service.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class PowerDeviceImportResult {
    private int successCount;
    private int failureCount;
    private List<String> errors;
}
