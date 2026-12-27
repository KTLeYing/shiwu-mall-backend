package com.shiwu.mall.review.service;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.review.dto.request.ReviewModerateRequest;
import com.shiwu.mall.review.dto.request.ReviewQueryRequest;
import com.shiwu.mall.review.dto.request.ReviewReplyRequest;
import com.shiwu.mall.review.dto.vo.AdminReviewPageVO;
import com.shiwu.mall.review.dto.vo.ReviewOptionVO;
import com.shiwu.mall.review.entity.ReviewRecord;
import com.shiwu.mall.review.enums.ReviewStatusEnum;
import com.shiwu.mall.review.exception.ReviewErrorCode;
import com.shiwu.mall.review.mapper.ReviewMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 后台商品评价独立权限边界及版本更新
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AdminReviewService {

    private final ReviewMapper reviewMapper;

    /**
     * 按商品名称评价正文和状态分页，不暴露管理原因
     */
    @PreAuthorize("hasAuthority('review:read')")
    @Transactional(readOnly = true)
    public AdminReviewPageVO page(ReviewQueryRequest input) {
        ReviewValidation.page(input);
        AdminReviewPageVO pageVO = new AdminReviewPageVO();
        pageVO.setRecords(reviewMapper.page(input, (long) (input.getPage() - 1) * input.getPageSize()));
        pageVO.getRecords().forEach(ReviewValidation::decorate);
        pageVO.setTotal(reviewMapper.count(input));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 返回后端状态枚举选项
     */
    @PreAuthorize("hasAuthority('review:read')")
    public List<ReviewOptionVO> options() {
        return Arrays.stream(ReviewStatusEnum.values()).map(status -> {
            ReviewOptionVO optionVO = new ReviewOptionVO();
            optionVO.setCode(status.getCode());
            optionVO.setDesc(status.getDesc());
            return optionVO;
        }).toList();
    }

    /**
     * 持评价行锁并校验版本，管理原因仅持久化不返回公开端
     */
    @PreAuthorize("hasAuthority('review:moderate')")
    @Transactional
    @AuditOperation(module = AdminModuleEnum.REVIEW, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.REVIEW, targetIdField = "id", summary = "调整商品评价展示状态")
    public void moderate(ReviewModerateRequest input, String operatorId) {
        if (input == null || !ReviewValidation.validStatus(input.getStatus())) {
            ReviewValidation.invalid();
        }
        String reason = ReviewValidation.text(input.getReason(), 256);
        locked(input.getId(), input.getVersion());
        changed(reviewMapper.moderate(input.getId(), input.getVersion(), input.getStatus(), reason, operatorId));
        log.info("[商品评价处理]变更展示状态完成, reviewId={}, status={}, operatorId={}", input.getId(), input.getStatus(), operatorId);
    }

    /**
     * 回复和隐藏共用评价版本，防止旧请求覆盖较新后台变更
     */
    @PreAuthorize("hasAuthority('review:reply')")
    @Transactional
    @AuditOperation(module = AdminModuleEnum.REVIEW, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.REVIEW, targetIdField = "id", summary = "回复商品评价")
    public void reply(ReviewReplyRequest input, String operatorId) {
        if (input == null) {
            ReviewValidation.invalid();
        }
        String reply = ReviewValidation.text(input.getReply(), 1000);
        locked(input.getId(), input.getVersion());
        changed(reviewMapper.reply(input.getId(), input.getVersion(), reply, operatorId));
        log.info("[商品评价处理]回复评价完成, reviewId={}, operatorId={}", input.getId(), operatorId);
    }

    private void locked(String id, Integer version) {
        ReviewValidation.id(id);
        if (version == null || version < 0) {
            ReviewValidation.invalid();
        }
        ReviewRecord item = reviewMapper.locked(id);
        if (item == null) {
            throw new BusinessException(ReviewErrorCode.NOT_FOUND);
        }
        if (!Objects.equals(version, item.getVersion())) {
            throw new BusinessException(ReviewErrorCode.VERSION_CONFLICT);
        }
    }

    private void changed(int count) {
        if (count != 1) {
            throw new BusinessException(ReviewErrorCode.VERSION_CONFLICT);
        }
    }
}
