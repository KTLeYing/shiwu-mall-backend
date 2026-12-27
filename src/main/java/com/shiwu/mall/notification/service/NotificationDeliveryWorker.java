package com.shiwu.mall.notification.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

import com.shiwu.mall.member.entity.MemberUser;
import com.shiwu.mall.member.mapper.MemberContactMapper;
import com.shiwu.mall.notification.entity.NotificationDelivery;
import com.shiwu.mall.notification.mapper.NotificationMapper;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 使用数据库租约投递邮件，SMTP至少一次尝试，固定Message-ID便于识别重试
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationDeliveryWorker {

    private final NotificationMapper notificationMapper;
    private final MemberContactMapper memberContactMapper;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${app.notification.enabled:false}")
    private boolean enabled;

    @Value("${app.notification.from:notification@shiwu.test}")
    private String from;

    @Value("${app.notification.batch-size:50}")
    private int batchSize;

    /**
     * 独立扫描一批到期任务，单条失败不阻断其他任务
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int processBatch() {
        if (!enabled) {
            return 0;
        }
        int processed = 0;
        for (String id : notificationMapper.dueIds(now(), Math.max(1, Math.min(batchSize, 100)))) {
            try {
                if (processOne(id)) {
                    processed++;
                }
            } catch (RuntimeException exception) {
                log.warn("[邮件通知处理]任务处理异常, taskId={}, errorType={}", id, exception.getClass().getSimpleName());
            }
        }
        return processed;
    }

    /**
     * 条件抢占两分钟租约，邮件发送始终在事务外执行，结果仅由当前令牌确认
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean processOne(String id) {
        if (!enabled) {
            return false;
        }
        LocalDateTime time = now();
        String token = UUID.randomUUID().toString();
        if (notificationMapper.claim(id, token, time, time.plusMinutes(2)) != 1) {
            return false;
        }
        NotificationDelivery task = notificationMapper.claimed(id, token);
        if (task == null) {
            return false;
        }
        if (task.getAttempts() > 5) {
            finish(id, token, "FAILED", "ATTEMPTS_EXHAUSTED", null);
            return true;
        }
        MemberUser member = memberContactMapper.current(task.getMemberId());
        if (member == null || !Integer.valueOf(1).equals(member.getStatus())
                || Boolean.FALSE.equals(member.getEmailNotificationEnabled())
                || task.getRecipient() == null || task.getRecipient().isBlank()
                || !Objects.equals(task.getRecipient(), member.getEmail())) {
            finish(id, token, "SKIPPED", "RECIPIENT_UNAVAILABLE", null);
            return true;
        }
        try {
            JavaMailSender sender = mailSenderProvider.getObject();
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(from);
            helper.setTo(task.getRecipient());
            helper.setSubject(task.getTitle());
            helper.setText(task.getContent(), false);
            sender.send(new FixedMessage(message, "<" + id + "@shiwu.notification>"));
            finish(id, token, "SENT", "", null);
        } catch (Exception exception) {
            String error = exception.getClass().getSimpleName();
            log.warn("[邮件通知处理]投递尝试失败, taskId={}, errorType={}", id, error);
            finish(id, token, task.getAttempts() >= 5 ? "FAILED" : "PENDING", error,
                    task.getAttempts() >= 5 ? null : now().plusSeconds(30L << (task.getAttempts() - 1)));
        }
        return true;
    }

    private void finish(String id, String token, String status, String error, LocalDateTime next) {
        notificationMapper.complete(id, token, status, error, next);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    /**
     * 防止JavaMail在重试保存时生成不同Message-ID
     */
    private static class FixedMessage extends MimeMessage {

        private final String fixedId;

        /**
         * 复制邮件会话并保存持久化任务标识
         */
        FixedMessage(MimeMessage original, String fixedId) throws MessagingException {
            super(original);
            this.fixedId = fixedId;
        }

        /**
         * 保存时始终使用同一任务Message-ID
         */
        @Override
        protected void updateMessageID() throws MessagingException {
            setHeader("Message-ID", fixedId);
        }
    }
}
