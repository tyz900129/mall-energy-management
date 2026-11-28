package com.wanyuecity.energy.repair.service.dto;

import lombok.Data;

import java.util.List;

/** 完结请求。 */
@Data
public class RepairCloseRequest {
    private String resolution;
    private List<String> closePhotoUrls;
}
