package com.shiwu.mall.member.dto.vo;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 后台会员最小信息及订单统计，不包含密码和认证版本
 */
@Data
public class MemberManagementVO {

    /**
     * 会员 ID，以字符串返回
     */
    private String id;

    /**
     * 登录用户名
     */
    private String username;

    /**
     * 会员展示编号
     */
    private String memberNo;

    /**
     * 会员昵称
     */
    private String nickname;

    /**
     * 脱敏邮箱
     */
    private String emailMasked;

    /**
     * 脱敏手机号
     */
    private String phoneMasked;

    /**
     * 性别说明
     */
    private String genderDesc;

    /**
     * 生日，历史缺失为空字符串
     */
    private String birthday;


    /**
     * 账号状态，1：启用，0：禁用
     */
    private Integer status;

    /**
     * 账号状态中文说明
     */
    private String statusDesc;

    /**
     * 数据库 UTC 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 数据库 UTC 最后更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    /**
     * 该会员全部订单数
     */
    private long orderCount;

    /**
     * 该会员历史已支付金额，整数分，不随后续退款减少
     */
    private long paidAmount;
}
