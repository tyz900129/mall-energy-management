package com.wanyuecity.energy.repair.service.dto;

import lombok.Data;

import java.util.List;

/** 完结请求。 */
@Data
public class RepairCloseRequest {
    /** DONE=已完成维修；OUT_OF_SCOPE=不在服务范围已沟通商户自行处理；TRANSFER_ENGINEERING=移交工程维修跟进 */
    private String resolutionType;
    private String resolution;
    private List<String> closePhotoUrls;
}
