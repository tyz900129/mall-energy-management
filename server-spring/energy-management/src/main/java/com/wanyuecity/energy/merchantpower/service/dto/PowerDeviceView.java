package com.wanyuecity.energy.merchantpower.service.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PowerDeviceView {

    private Long id;
    private Long merchantId;
    private String merchantCode;
    private String merchantName;
    private String contactName;
    private String contactPhone;
    private Long stallId;
    private String stallCode;
    private String stallName;
    private String floorName;

    private Long managerUserId;
    private String managerName;
    private String managerPhone;

    private String deviceName;
    private String deviceType;
    private String deviceTypeLabel;
    private String brand;
    private String model;
    private BigDecimal ratedPowerKw;
    private Integer quantity;
    private BigDecimal totalPowerKw;
    private String checkCycle;
    private String checkCycleLabel;
    private Integer cycleDays;
    private String lastCheckAt;
    private String nextCheckAt;
    private String status;
    private String archivedAt;
    private String archiveReason;
    private String remark;
    private String createdBy;
    private String updatedBy;
    private String createdAt;
    private String updatedAt;
}
