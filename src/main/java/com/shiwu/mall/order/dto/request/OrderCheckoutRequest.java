package com.shiwu.mall.order.dto.request;

import lombok.Data;
import java.util.List;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * OrderCheckoutRequest业务数据
 */
@Data
public class OrderCheckoutRequest {

    /**
     * 收货地址标识
     */
    @NotBlank
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "标识格式不正确")
    private String addressId;

    /**
     * 确认地址的编辑版本号
     */
    @Min(0)
    private Integer addressVersion;

    /**
     * 待结算商品
     */
    @NotEmpty
    @Size(max = 100)
    private List<@Valid OrderItemRequest> items;

    /**
     * 购物车条目标识
     */
    @Size(max = 100)
    private List<@Pattern(regexp = "[1-9][0-9]{0,18}") String> cartItemIds = List.of();

    /**
     * 确认应付金额，单位分
     */
    @Min(0)
    private Long expectedAmount;

    /**
     * 提交幂等键
     */
    @Size(max = 128)
    private String requestKey;

    /**
     * 订单备注
     */
    @Size(max = 256)
    private String remark = "";

    /**
     * 可选会员优惠券标识，不传则不使用优惠券
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}", message = "优惠券标识格式不正确")
    private String couponId;

}
