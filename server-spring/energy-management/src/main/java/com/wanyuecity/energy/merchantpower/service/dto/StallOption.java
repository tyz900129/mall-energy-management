package com.wanyuecity.energy.merchantpower.service.dto;

import lombok.Data;

@Data
public class StallOption {
    private Long id;
    private String stallCode;
    private String stallName;
    private String floorName;
    private Boolean merchantBound;
}
