package com.shiwu.mall.notification.mapper;

import java.time.LocalDateTime;
import java.util.List;

import com.shiwu.mall.notification.dto.request.NotificationQueryRequest;
import com.shiwu.mall.notification.dto.vo.AdminNotificationVO;
import com.shiwu.mall.notification.dto.vo.NotificationVO;
import com.shiwu.mall.notification.entity.NotificationDelivery;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 持久化站内消息及多实例邮件租约
 */
@Mapper
public interface NotificationMapper {

    /**
     * 读取已存在事件消息
     */
    Long messageId(String eventKey);

    /**
     * 写入安全站内消息
     */
    int insertMessage(@Param("id") long id, @Param("memberId") String memberId, @Param("eventKey") String eventKey, @Param("type") String type, @Param("title") String title, @Param("content") String content, @Param("orderId") String orderId, @Param("orderNo") String orderNo);

    /**
     * 写入独立邮件任务
     */
    int insertDelivery(@Param("id") long id, @Param("messageId") long messageId, @Param("recipient") String recipient, @Param("status") String status);

    /**
     * 分页读取本人消息
     */
    List<NotificationVO> memberPage(@Param("memberId") String memberId, @Param("input") NotificationQueryRequest input, @Param("offset") long offset);

    /**
     * 统计本人消息
     */
    long memberCount(@Param("memberId") String memberId, @Param("input") NotificationQueryRequest input);

    /**
     * 统计本人未读消息
     */
    long unreadCount(String memberId);

    /**
     * 不区分未知及其他会员消息
     */
    int ownedCount(@Param("id") String id, @Param("memberId") String memberId);

    /**
     * 幂等标记本人消息已读
     */
    int markRead(@Param("id") String id, @Param("memberId") String memberId);

    /**
     * 标记本人全部未读消息
     */
    int markAllRead(String memberId);

    /**
     * 读取脱敏投递分页
     */
    List<AdminNotificationVO> adminPage(@Param("input") NotificationQueryRequest input, @Param("offset") long offset);

    /**
     * 统计后台投递
     */
    long adminCount(@Param("input") NotificationQueryRequest input);

    /**
     * 仅重置失败任务
     */
    int retry(@Param("id") String id, @Param("operatorId") String operatorId);

    /**
     * 查找到期任务及租约过期任务
     */
    List<String> dueIds(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /**
     * 通过条件更新抢占数据库租约
     */
    int claim(@Param("id") String id, @Param("token") String token, @Param("now") LocalDateTime now, @Param("until") LocalDateTime until);

    /**
     * 读取本次租约任务
     */
    NotificationDelivery claimed(@Param("id") String id, @Param("token") String token);

    /**
     * 令牌一致时确认结果
     */
    int complete(@Param("id") String id, @Param("token") String token, @Param("status") String status, @Param("error") String error, @Param("next") LocalDateTime next);
}
