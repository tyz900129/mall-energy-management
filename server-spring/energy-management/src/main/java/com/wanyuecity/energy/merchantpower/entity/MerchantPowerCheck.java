package com.wanyuecity.energy.merchantpower.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 商户用电检查单（P1 扫码检查写入；P0 仅建表）。 */
@Data
@TableName("merchant_power_check")
public class MerchantPowerCheck {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String checkNo;
    private Long merchantId;
    private Long stallId;
    private Long planId;
    private Long taskId;
    private String periodKey;
    private String checkType;
    private Long checkerId;
    private String checkerName;
    private LocalDateTime checkedAt;
    private String result;
    private Integer issueCount;
    private String photoUrlsJson;
    private String remark;
    private LocalDateTime createdAt;
}
