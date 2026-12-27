package com.shiwu.mall.order.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.order.dto.request.OrderQueryRequest;
import com.shiwu.mall.order.dto.vo.OrderExportRowVO;
import com.shiwu.mall.order.dto.vo.OrderExportVO;
import com.shiwu.mall.order.enums.OrderStatusEnum;
import com.shiwu.mall.order.exception.OrderErrorCode;
import com.shiwu.mall.order.mapper.OrderMapper;
import com.shiwu.mall.order.util.OrderCsvWriter;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 在同一可重复读快照中限制并导出订单
 */
@Service
@RequiredArgsConstructor
public class OrderExportService {

    private static final int EXPORT_LIMIT = 5000;
    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderMapper orderMapper;
    private final Validator validator;

    /**
     * 复用筛选条件并忽略分页，审计仅记录请求筛选参数
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @AuditOperation(module = AdminModuleEnum.ORDER, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.ORDER, summary = "导出订单")
    public OrderExportVO export(OrderQueryRequest input) {
        if (input == null || List.of("status", "orderNo", "memberId").stream()
                .anyMatch(field -> !validator.validateProperty(input, field).isEmpty())
                || (input.getStartTime() != null && input.getEndTime() != null
                && input.getStartTime().isAfter(input.getEndTime()))) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
        long total = orderMapper.count(input, null);
        if (total > EXPORT_LIMIT) {
            throw new BusinessException(OrderErrorCode.EXPORT_LIMIT);
        }
        List<OrderExportRowVO> rows = orderMapper.exportRows(input, null, EXPORT_LIMIT);
        if (rows.size() != total) {
            throw new IllegalStateException("订单导出快照数量不一致");
        }
        StringBuilder content = new StringBuilder("\uFEFF");
        content.append(OrderCsvWriter.row("订单编号", "状态", "商品金额", "优惠", "运费", "实付", "物流公司", "运单号", "创建时间", "更新时间"));
        for (OrderExportRowVO row : rows) {
            String status = Arrays.stream(OrderStatusEnum.values()).filter(value -> value.getCode().equals(row.getStatus()))
                    .map(OrderStatusEnum::getDesc).findFirst().orElse("未知状态");
            content.append(OrderCsvWriter.row(row.getOrderNo(), status, money(row.getTotalAmount()), money(row.getDiscountAmount()),
                    money(row.getShippingAmount()), money(row.getPayAmount()), row.getCarrier(), row.getTrackingNo(),
                    time(row.getCreateTime()), time(row.getUpdateTime())));
        }
        OrderExportVO exportVO = new OrderExportVO();
        exportVO.setFileName("订单导出_" + LocalDateTime.now(BEIJING).format(FILE_TIME) + ".csv");
        exportVO.setContent(content.toString());
        return exportVO;
    }

    private String money(Long amount) {
        return BigDecimal.valueOf(amount == null ? 0 : amount, 2).toPlainString();
    }

    private String time(LocalDateTime time) {
        return time == null ? "" : time.atOffset(ZoneOffset.UTC).atZoneSameInstant(BEIJING).format(DATE_TIME);
    }
}
