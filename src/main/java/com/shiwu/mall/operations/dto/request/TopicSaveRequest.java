package com.shiwu.mall.operations.dto.request;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 保存首页专题
 */
@Data
public class TopicSaveRequest {

    /**
     * 专题ID，以字符串传输
     */
    private String id;

    /**
     * 标题，最多64字
     */
    @NotBlank(message = "请填写专题标题")
    private String title;

    /**
     * 简介，最多512字
     */
    @NotBlank(message = "请填写专题简介")
    private String description;

    /**
     * 封面图片ID
     */
    @NotBlank(message = "请上传专题封面")
    private String imageId;

    /**
     * 状态，1启用0禁用
     */
    @NotNull(message = "请选择专题状态")
    private Integer status;

    /**
     * 升序排序值
     */
    @NotNull(message = "请填写排序值")
    private Integer sortOrder;

    /**
     * UTC开始时间，包含此时刻
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @NotNull(message = "活动时间不能为空")
    private LocalDateTime startsAt;

    /**
     * UTC结束时间，不包含此时刻
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @NotNull(message = "活动时间不能为空")
    private LocalDateTime endsAt;

    /**
     * 编辑版本
     */
    private Integer version;

    /**
     * 按顺序排列的1至50个商品ID
     */
    @NotNull(message = "商品集合不能为空")
    @Size(min = 1, max = 50, message = "请选择1至50件商品")
    private List<String> productIds;

}

