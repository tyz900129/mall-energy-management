package com.wanyuecity.energy.merchantpower.service.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MerchantContactRequest {

    @Size(max = 64, message = "负责人姓名不能超过64个字符")
    private String contactName;

    @Size(max = 32, message = "联系电话不能超过32个字符")
    private String contactPhone;
}
