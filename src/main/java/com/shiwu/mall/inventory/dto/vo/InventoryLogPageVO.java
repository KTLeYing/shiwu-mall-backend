package com.shiwu.mall.inventory.dto.vo;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * InventoryLogPageVO业务数据
 */
@Data
public class InventoryLogPageVO {

    /**
     * 分页记录
     */
    private List<InventoryLogVO> records;

    /**
     * 总记录数
     */
    private long total;

    /**
     * 页码
     */
    private int page;

    /**
     * 每页条数
     */
    private int pageSize;

}
