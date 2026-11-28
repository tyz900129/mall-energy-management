package com.wanyuecity.energy.merchantpower.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 商户铺位自有用电设备台账。生命周期：ACTIVE → ARCHIVED，不物理删除。 */
@Data
@TableName("merchant_power_device")
public class MerchantPowerDevice {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long merchantId;
    private Long stallId;
    private String deviceName;
    private String deviceType;
    private String brand;
    private String model;
    private BigDecimal ratedPowerKw;
    private Integer quantity;
    private String checkCycle;
    private Integer cycleDays;
    private LocalDateTime lastCheckAt;
    private LocalDateTime nextCheckAt;
    private String status;
    private LocalDateTime archivedAt;
    private String archiveReason;
    private String remark;
    private String createdBy;
    private String updatedBy;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
