package com.shiwu.mall.order.dto.vo;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderOperationVO业务数据
 */
@Data
public class OrderOperationVO {

    /**
     * 记录标识，以字符串返回
     */
    private String id;

    /**
     * 业务操作动作编码
     */
    private String action;

    /**
     * 业务操作中文说明
     */
    private String description;

    /**
     * 操作人标识，以字符串返回
     */
    private String operatorId;

    /**
     * 创建时间，数据库UTC时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

}
