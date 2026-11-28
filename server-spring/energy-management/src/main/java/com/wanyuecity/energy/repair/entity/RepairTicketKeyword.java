package com.wanyuecity.energy.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 工单-关键词关联（供词云）。 */
@Data
@TableName("repair_ticket_keyword")
public class RepairTicketKeyword {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ticketId;
    private String keyword;
    private String category;
    private LocalDateTime createdAt;
}
