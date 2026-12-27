package com.shiwu.mall.member.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 保存会员账号持久化字段
 */
@Data
@TableName("shiwu_member_user")
public class MemberUser {

    /**
     * 雪花算法生成的会员主键 ID
     */
    @TableId
    private Long id;

    /**
     * 会员登录用户名，去除首尾空格并统一为小写
     */
    private String username;

    /**
     * 包含算法标识的 BCrypt 密码摘要
     */
    private String passwordHash;

    /**
     * 会员昵称
     */
    private String nickname;

    /**
     * 随机生成且不可修改的会员展示编号
     */
    private String memberNo;

    /**
     * 资料并发版本，与认证版本独立
     */
    private Integer profileVersion;

    /**
     * 通知邮箱
     */
    private String email;

    /**
     * 大陆手机号
     */
    private String phone;

    /**
     * 性别编码
     */
    private String gender;

    /**
     * 会员生日
     */
    private LocalDate birthday;

    /**
     * 邮件通知开关
     */
    private Boolean emailNotificationEnabled;

    /**
     * 联系资料独立并发版本
     */
    private Integer contactVersion;


    /**
     * 账号状态，1：启用，0：禁用
     */
    private Integer status;

    /**
     * 认证版本号，用于判断已有会员会话是否仍然有效
     */
    private Long authVersion;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间，由业务更新时维护
     */
    private LocalDateTime updateTime;

    /**
     * 创建人标识，系统初始化使用 SYSTEM，业务操作使用账号 ID
     */
    private String createBy;

    /**
     * 最后更新人标识，由业务更新时维护
     */
    private String updateBy;
}
