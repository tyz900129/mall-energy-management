package com.wanyuecity.energy.merchantpower.service.dto;

import lombok.Data;

@Data
public class MerchantOption {
    private Long id;
    private String merchantCode;
    private String merchantName;
    private String contactName;
    private String contactPhone;
    private Integer stallCount;
}
