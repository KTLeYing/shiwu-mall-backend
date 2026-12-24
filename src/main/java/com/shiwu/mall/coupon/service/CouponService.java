package com.shiwu.mall.coupon.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.coupon.dto.request.CouponGrantRequest;
import com.shiwu.mall.coupon.dto.request.CouponQueryRequest;
import com.shiwu.mall.coupon.dto.request.CouponSaveRequest;
import com.shiwu.mall.coupon.dto.request.CouponStatusRequest;
import com.shiwu.mall.coupon.dto.vo.CouponPageVO;
import com.shiwu.mall.coupon.dto.vo.CouponTemplateVO;
import com.shiwu.mall.coupon.dto.vo.MemberCouponVO;
import com.shiwu.mall.coupon.enums.MemberCouponStatusEnum;
import com.shiwu.mall.coupon.exception.CouponErrorCode;
import com.shiwu.mall.coupon.mapper.CouponMapper;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import com.shiwu.mall.order.dto.vo.OrderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 共享数据库事务保证发放总量、会员唯一券和订单优惠状态一致
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CouponService {

    private final CouponMapper couponMapper;
    private final MemberResourceMapper memberResourceMapper;

    /**
     * 创建规则不可变的模板，金额统一使用整数分
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.COUPON, action = AdminAuditActionEnum.CREATE,
            targetType = AdminAuditTargetEnum.COUPON_TEMPLATE, resolveSaveAction = true, summary = "创建优惠券模板")
    public String save(CouponSaveRequest input, String operatorId) {
        if (input == null || input.getName() == null || input.getName().isBlank() || input.getName().length() > 128
                || input.getThresholdAmount() == null || input.getThresholdAmount() <= 0 || input.getThresholdAmount() > 9007199254740991L
                || input.getDiscountAmount() == null || input.getDiscountAmount() <= 0 || input.getDiscountAmount() >= input.getThresholdAmount()
                || input.getTotalCount() == null || input.getTotalCount() < 1 || input.getTotalCount() > 1000000
                || input.getStartTime() == null || input.getEndTime() == null || !input.getStartTime().isBefore(input.getEndTime())) {
            throw new BusinessException(CouponErrorCode.INVALID_REQUEST);
        }
        String id = Long.toString(IdGenerator.nextId());
        couponMapper.insertTemplate(id, input, operatorId);
        log.info("[优惠券处理]创建模板完成, templateId={}, operatorId={}", id, operatorId);
        return id;
    }

    /**
     * 模板仅允许启停，已锁定订单继续使用原优惠快照
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.COUPON, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.COUPON_TEMPLATE, targetIdField = "id", summary = "启停优惠券模板")
    public void changeStatus(CouponStatusRequest input, String operatorId) {
        if (input == null || !validId(input.getId()) || input.getStatus() == null || (input.getStatus() != 0 && input.getStatus() != 1)) {
            throw new BusinessException(CouponErrorCode.INVALID_REQUEST);
        }
        CouponTemplateVO templateVO = template(input.getId(), true);
        if (!Objects.equals(templateVO.getStatus(), input.getStatus())) {
            couponMapper.changeStatus(input.getId(), input.getStatus(), operatorId);
            log.info("[优惠券处理]启停模板完成, templateId={}, status={}, operatorId={}", input.getId(), input.getStatus(), operatorId);
        }
    }

    /**
     * 后台指定会员发放，与会员领取共享幂等和总量限制
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.COUPON, action = AdminAuditActionEnum.CREATE,
            targetType = AdminAuditTargetEnum.COUPON_MEMBER, resolveSaveAction = true, summary = "发放会员优惠券")
    public String grant(CouponGrantRequest input, String operatorId) {
        if (input == null) {
            throw new BusinessException(CouponErrorCode.INVALID_REQUEST);
        }
        return issue(input.getMemberId(), input.getTemplateId(), operatorId);
    }

    /**
     * 领取模板对应的唯一会员券，重复请求先返回原券
     */
    @Transactional
    public String claim(String memberId, String templateId) {
        return issue(memberId, templateId, memberId);
    }

    /**
     * 查询后台模板分页与启停中文状态
     */
    public CouponPageVO page(CouponQueryRequest input) {
        if (input == null || input.getPage() == null || input.getPage() < 1 || input.getPage() > 1000000
                || input.getPageSize() == null || input.getPageSize() < 1 || input.getPageSize() > 100
                || (input.getStatus() != null && input.getStatus() != 0 && input.getStatus() != 1)
                || (input.getKeyword() != null && input.getKeyword().length() > 128)) {
            throw new BusinessException(CouponErrorCode.INVALID_REQUEST);
        }
        CouponPageVO pageVO = new CouponPageVO();
        List<CouponTemplateVO> templateVOs = couponMapper.page(input, (long) (input.getPage() - 1) * input.getPageSize());
        templateVOs.forEach(item -> item.setStatusDesc(Integer.valueOf(1).equals(item.getStatus()) ? "启用" : "停用"));
        pageVO.setRecords(templateVOs);
        pageVO.setTotal(couponMapper.count(input));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 领取中心展示有效启用模板及领取标志，已领完券保留展示
     */
    public List<CouponTemplateVO> center(String memberId) {
        return couponMapper.center(memberId, now());
    }

    /**
     * 当前会员券派生失效状态，锁定和已使用状态优先
     */
    public List<MemberCouponVO> mine(String memberId) {
        List<MemberCouponVO> memberCouponVOs = couponMapper.mine(memberId);
        LocalDateTime currentTime = now();
        for (MemberCouponVO couponVO : memberCouponVOs) {
            if (MemberCouponStatusEnum.AVAILABLE.getCode().equals(couponVO.getStatus())) {
                if (!Integer.valueOf(1).equals(couponVO.getTemplateStatus())) {
                    couponVO.setStatus(MemberCouponStatusEnum.DISABLED.getCode());
                } else if (couponVO.getStartTime() == null || currentTime.isBefore(couponVO.getStartTime())) {
                    couponVO.setStatus(MemberCouponStatusEnum.NOT_STARTED.getCode());
                } else if (couponVO.getEndTime() == null || !currentTime.isBefore(couponVO.getEndTime())) {
                    couponVO.setStatus(MemberCouponStatusEnum.EXPIRED.getCode());
                }
            }
            couponVO.setStatusDesc(MemberCouponStatusEnum.valueOf(couponVO.getStatus()).getDesc());
        }
        return memberCouponVOs;
    }

    /**
     * 试算自有可用券，创建时按商品之后模板再会员券的顺序锁定
     */
    @Transactional
    public MemberCouponVO quote(String memberId, String couponId, long totalAmount, boolean lock) {
        if (!validId(couponId)) {
            throw new BusinessException(CouponErrorCode.INVALID_REQUEST);
        }
        MemberCouponVO couponVO = couponMapper.memberCoupon(couponId, memberId, false);
        if (couponVO == null) {
            throw new BusinessException(CouponErrorCode.NOT_FOUND);
        }
        CouponTemplateVO templateVO = template(couponVO.getTemplateId(), lock);
        if (lock) {
            couponVO = couponMapper.memberCoupon(couponId, memberId, true);
        }
        if (couponVO == null || !MemberCouponStatusEnum.AVAILABLE.getCode().equals(couponVO.getStatus())
                || (couponVO.getOrderId() != null && !"0".equals(couponVO.getOrderId()))) {
            throw new BusinessException(CouponErrorCode.STATE_CONFLICT);
        }
        requireEffective(templateVO);
        if (templateVO.getThresholdAmount() == null || templateVO.getDiscountAmount() == null
                || templateVO.getDiscountAmount() <= 0 || templateVO.getDiscountAmount() >= templateVO.getThresholdAmount()) {
            throw new BusinessException(CouponErrorCode.UNAVAILABLE);
        }
        if (totalAmount < templateVO.getThresholdAmount()) {
            throw new BusinessException(CouponErrorCode.THRESHOLD_NOT_MET);
        }
        couponVO.setName(templateVO.getName());
        couponVO.setDiscountAmount(templateVO.getDiscountAmount());
        couponVO.setThresholdAmount(templateVO.getThresholdAmount());
        return couponVO;
    }

    /**
     * 在创建订单事务内绑定会员券，条件更新防止同时占用
     */
    @Transactional
    public void lockForOrder(String memberId, String couponId, String orderId) {
        if (couponMapper.lockForOrder(couponId, memberId, orderId) != 1) {
            throw new BusinessException(CouponErrorCode.STATE_CONFLICT);
        }
    }

    /**
     * 在订单锁和库存处理之后核销或释放，不回锁会员或重验模板有效期
     */
    @Transactional
    public void finish(OrderVO orderVO, boolean used, String operatorId) {
        if (orderVO.getCouponId() == null || orderVO.getCouponId().isBlank() || "0".equals(orderVO.getCouponId())) {
            return;
        }
        if (couponMapper.finish(orderVO.getCouponId(), orderVO.getMemberId(), orderVO.getId(), used, operatorId) != 1) {
            throw new BusinessException(CouponErrorCode.STATE_CONFLICT);
        }
        log.info("[优惠券处理]订单优惠券状态变更, couponId={}, orderId={}, used={}", orderVO.getCouponId(), orderVO.getId(), used);
    }

    private String issue(String memberId, String templateId, String operatorId) {
        if (!validId(memberId) || !validId(templateId)) {
            throw new BusinessException(CouponErrorCode.INVALID_REQUEST);
        }
        if (memberResourceMapper.lockMember(memberId) == null) {
            throw new BusinessException(CouponErrorCode.MEMBER_NOT_FOUND);
        }
        // 会员父行串行化领取，普通查询避免不存在唯一键的间隙锁
        String existing = couponMapper.issuedId(templateId, memberId);
        if (existing != null) {
            return existing;
        }
        CouponTemplateVO templateVO = template(templateId, true);
        requireEffective(templateVO);
        if (couponMapper.increaseIssued(templateId, operatorId) != 1) {
            throw new BusinessException(CouponErrorCode.SOLD_OUT);
        }
        String id = Long.toString(IdGenerator.nextId());
        try {
            couponMapper.insertMember(id, templateId, memberId, operatorId);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(CouponErrorCode.STATE_CONFLICT);
        }
        log.info("[优惠券处理]发放会员券完成, templateId={}, memberId={}, couponId={}, operatorId={}", templateId, memberId, id, operatorId);
        return id;
    }

    private CouponTemplateVO template(String id, boolean lock) {
        CouponTemplateVO templateVO = couponMapper.template(id, lock);
        if (templateVO == null) {
            throw new BusinessException(CouponErrorCode.NOT_FOUND);
        }
        return templateVO;
    }

    private void requireEffective(CouponTemplateVO templateVO) {
        LocalDateTime currentTime = now();
        if (!Integer.valueOf(1).equals(templateVO.getStatus()) || templateVO.getStartTime() == null || templateVO.getEndTime() == null
                || currentTime.isBefore(templateVO.getStartTime()) || !currentTime.isBefore(templateVO.getEndTime())) {
            throw new BusinessException(CouponErrorCode.UNAVAILABLE);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private boolean validId(String id) {
        if (id == null || !id.matches("[1-9][0-9]{0,18}")) {
            return false;
        }
        try {
            return Long.parseLong(id) > 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }
}
