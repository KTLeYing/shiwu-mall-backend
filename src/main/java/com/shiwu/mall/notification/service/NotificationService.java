package com.shiwu.mall.notification.service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.dto.vo.EnumOptionVO;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.notification.dto.request.NotificationQueryRequest;
import com.shiwu.mall.notification.dto.vo.AdminNotificationPageVO;
import com.shiwu.mall.notification.dto.vo.NotificationPageVO;
import com.shiwu.mall.notification.enums.DeliveryStatusEnum;
import com.shiwu.mall.notification.enums.NotificationTypeEnum;
import com.shiwu.mall.notification.exception.NotificationErrorCode;
import com.shiwu.mall.notification.mapper.NotificationMapper;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按会话归属读取通知及管理安全投递视图
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationMapper notificationMapper;

    /**
     * 分页读取本人消息
     */
    public NotificationPageVO page(String memberId, NotificationQueryRequest input) {
        validate(input);
        NotificationPageVO page = new NotificationPageVO();
        page.setRecords(notificationMapper.memberPage(memberId, input, (long) (input.getPage() - 1) * input.getPageSize()));
        page.getRecords().forEach(record -> record.setTypeDesc(NotificationTypeEnum.valueOf(record.getType()).getDesc()));
        page.setTotal(notificationMapper.memberCount(memberId, input));
        page.setPage(input.getPage());
        page.setPageSize(input.getPageSize());
        return page;
    }

    /**
     * 查询当前会员未读整数
     */
    public long unreadCount(String memberId) {
        return notificationMapper.unreadCount(memberId);
    }

    /**
     * 未知与他人消息统一报不存在，重复已读保持幂等
     */
    @Transactional
    public void read(String memberId, String id) {
        requireId(id);
        if (notificationMapper.ownedCount(id, memberId) != 1) {
            throw new BusinessException(NotificationErrorCode.NOT_FOUND);
        }
        notificationMapper.markRead(id, memberId);
    }

    /**
     * 仅标记本人未读消息
     */
    @Transactional
    public void readAll(String memberId) {
        notificationMapper.markAllRead(memberId);
    }

    /**
     * 分页读取投递，不返回原始邮箱或租约令牌
     */
    public AdminNotificationPageVO adminPage(NotificationQueryRequest input) {
        validate(input);
        AdminNotificationPageVO page = new AdminNotificationPageVO();
        page.setRecords(notificationMapper.adminPage(input, (long) (input.getPage() - 1) * input.getPageSize()));
        page.getRecords().forEach(record -> {
            record.setTypeDesc(NotificationTypeEnum.valueOf(record.getType()).getDesc());
            record.setDeliveryStatusDesc(DeliveryStatusEnum.valueOf(record.getDeliveryStatus()).getDesc());
            String error = record.getLastError();
            record.setLastError(error == null || error.isBlank() ? "" : "RECIPIENT_UNAVAILABLE".equals(error)
                    ? "邮箱变更、关闭通知或账号不可用，已跳过" : "ATTEMPTS_EXHAUSTED".equals(error)
                    ? "自动尝试次数已用尽" : "邮件投递失败，请检查邮件服务配置");
        });
        page.setTotal(notificationMapper.adminCount(input));
        page.setPage(input.getPage());
        page.setPageSize(input.getPageSize());
        return page;
    }

    /**
     * 仅失败任务允许人工重试，原创建审计保留
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.NOTIFICATION, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.NOTIFICATION, targetIdField = "id", summary = "重试失败邮件")
    public void retry(String id, String operatorId) {
        requireId(id);
        if (notificationMapper.retry(id, operatorId) != 1) {
            throw new BusinessException(NotificationErrorCode.RETRY_CONFLICT);
        }
    }

    /**
     * 返回类型及投递状态字典
     */
    public Map<String, List<EnumOptionVO>> options() {
        return Map.of("types", Arrays.stream(NotificationTypeEnum.values()).map(value -> option(value.getCode(), value.getDesc())).toList(),
                "deliveryStatuses", Arrays.stream(DeliveryStatusEnum.values()).map(value -> option(value.getCode(), value.getDesc())).toList());
    }

    private EnumOptionVO option(String code, String desc) {
        EnumOptionVO option = new EnumOptionVO(code, desc);
        return option;
    }

    private void validate(NotificationQueryRequest input) {
        if (input == null || input.getPage() == null || input.getPage() < 1 || input.getPage() > 1000000
                || input.getPageSize() == null || input.getPageSize() < 1 || input.getPageSize() > 100
                || (input.getOrderNo() != null && input.getOrderNo().length() > 64)
                || (input.getType() != null && !input.getType().isEmpty() && Arrays.stream(NotificationTypeEnum.values()).noneMatch(value -> value.getCode().equals(input.getType())))
                || (input.getDeliveryStatus() != null && !input.getDeliveryStatus().isEmpty() && Arrays.stream(DeliveryStatusEnum.values()).noneMatch(value -> value.getCode().equals(input.getDeliveryStatus())))) {
            throw new BusinessException(NotificationErrorCode.INVALID_REQUEST);
        }
    }

    private void requireId(String id) {
        if (id == null || !id.matches("[1-9][0-9]{0,18}")) {
            throw new BusinessException(NotificationErrorCode.INVALID_REQUEST);
        }
    }
}
