package com.shiwu.mall.coupon.dto.vo;

import lombok.Data;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * 当前会员券与实时有效状态
 */
@Data
public class MemberCouponVO {

    /**
     * 标识，以字符串返回
     */
    private String id;

    /**
     * 优惠券名称
     */
    private String name;

    /**
     * 满减门槛，单位分
     */
    private Long thresholdAmount;

    /**
     * 减免金额，单位分
     */
    private Long discountAmount;

    /**
     * 开始时间，UTC
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    /**
     * 结束时间，UTC，不含此刻
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    /**
     * 模板标识，以字符串返回
     */
    private String templateId;

    /**
     * 所属会员标识
     */
    @JsonIgnore
    private String memberId;

    /**
     * 锁定或核销订单标识
     */
    @JsonIgnore
    private String orderId;

    /**
     * 模板启停状态，仅用于计算有效状态
     */
    @JsonIgnore
    private Integer templateStatus;

    /**
     * 状态AVAILABLE、LOCKED、USED、EXPIRED、DISABLED、NOT_STARTED
     */
    private String status;

    /**
     * 状态中文说明
     */
    private String statusDesc;
}
