package com.shiwu.mall.notification.service;

import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.entity.MemberUser;
import com.shiwu.mall.member.mapper.MemberContactMapper;
import com.shiwu.mall.notification.enums.NotificationTypeEnum;
import com.shiwu.mall.notification.mapper.NotificationMapper;
import com.shiwu.mall.order.dto.vo.OrderVO;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 订单事务内创建站内消息和邮件任务，SMTP不参与主业务事务
 */
@Service
@RequiredArgsConstructor
public class NotificationEventService {

    private final NotificationMapper notificationMapper;
    private final MemberContactMapper memberContactMapper;

    @Value("${app.notification.enabled:false}")
    private boolean enabled;

    /**
     * 发货及退款实际变化后在原事务中生成幂等事件
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void create(OrderVO order, NotificationTypeEnum type, String eventKey) {
        if (!enabled || notificationMapper.messageId(eventKey) != null) {
            return;
        }
        long messageId = IdGenerator.nextId();
        String content = "订单" + order.getOrderNo() + "：" + type.getDesc() + "，请前往站内订单详情查看";
        try {
            notificationMapper.insertMessage(messageId, order.getMemberId(), eventKey, type.getCode(), type.getDesc(), content, order.getId(), order.getOrderNo());
        } catch (DuplicateKeyException exception) {
            if (notificationMapper.messageId(eventKey) != null) {
                return;
            }
            throw exception;
        }
        MemberUser member = memberContactMapper.current(order.getMemberId());
        String recipient = member == null ? null : member.getEmail();
        boolean eligible = member != null && Integer.valueOf(1).equals(member.getStatus())
                && !Boolean.FALSE.equals(member.getEmailNotificationEnabled()) && recipient != null && !recipient.isBlank();
        notificationMapper.insertDelivery(IdGenerator.nextId(), messageId, recipient, eligible ? "PENDING" : "SKIPPED");
    }
}
