package com.shiwu.mall.member.service;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.member.dto.request.MemberOrderQueryRequest;
import com.shiwu.mall.member.dto.request.MemberQueryRequest;
import com.shiwu.mall.member.dto.request.MemberStatusRequest;
import com.shiwu.mall.member.dto.vo.MemberManagementVO;
import com.shiwu.mall.member.dto.vo.MemberPageVO;
import com.shiwu.mall.member.entity.MemberUser;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.mapper.MemberManagementMapper;
import com.shiwu.mall.order.dto.request.OrderQueryRequest;
import com.shiwu.mall.order.dto.vo.OrderPageVO;
import com.shiwu.mall.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 后台查询会员及串行化启停，跨实例由认证版本拒绝旧会话
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MemberManagementService {

    private final MemberManagementMapper memberManagementMapper;

    private final OrderService orderService;

    /**
     * 按用户名或昵称的字面量关键词和状态分页
     */
    public MemberPageVO page(MemberQueryRequest input) {
        if (input == null || !validPage(input.getPage(), input.getPageSize())
                || (input.getStatus() != null && input.getStatus() != 0 && input.getStatus() != 1)
                || (input.getKeyword() != null && input.getKeyword().length() > 64)) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
        input.setKeyword(input.getKeyword() == null ? "" : input.getKeyword().trim());
        MemberPageVO pageVO = new MemberPageVO();
        pageVO.setRecords(memberManagementMapper.page(input, (long) (input.getPage() - 1) * input.getPageSize()));
        pageVO.getRecords().forEach(this::decorate);
        pageVO.setTotal(memberManagementMapper.count(input));
        pageVO.setPage(input.getPage());
        pageVO.setPageSize(input.getPageSize());
        return pageVO;
    }

    /**
     * 详情只返回明确声明的公开管理字段
     */
    public MemberManagementVO detail(String id) {
        MemberManagementVO memberVO = memberManagementMapper.detail(validId(id));
        if (memberVO == null) {
            throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        decorate(memberVO);
        return memberVO;
    }

    /**
     * 仅接受分页并固定目标会员，复用后台订单图片和详情格式
     */
    public OrderPageVO orders(String id, MemberOrderQueryRequest input) {
        if (input == null || !validPage(input.getPage(), input.getPageSize())) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
        String memberId = detail(id).getId();
        OrderQueryRequest orderQueryRequest = new OrderQueryRequest();
        orderQueryRequest.setMemberId(memberId);
        orderQueryRequest.setPage(input.getPage());
        orderQueryRequest.setPageSize(input.getPageSize());
        return orderService.page(null, orderQueryRequest);
    }

    /**
     * 同一会员的并发状态设置使用数据库行锁，重复设置不增加认证版本
     */
    @Transactional
    @AuditOperation(module = AdminModuleEnum.MEMBER, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.MEMBER, targetIdField = "id", summary = "修改会员状态")
    public void changeStatus(MemberStatusRequest input, String operatorId) {
        if (input == null || input.getStatus() == null || (input.getStatus() != 0 && input.getStatus() != 1)) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
        String id = validId(input.getId());
        MemberUser member = memberManagementMapper.lock(id);
        if (member == null) {
            throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        if (input.getStatus().equals(member.getStatus())) {
            return;
        }
        if (memberManagementMapper.changeStatus(id, input.getStatus(), operatorId) != 1) {
            throw new BusinessException(MemberErrorCode.STATUS_CONFLICT);
        }
        log.info("[会员状态处理]会员状态变更, operatorId={}, targetId={}, status={}", operatorId, id, input.getStatus());
    }

    private boolean validPage(Integer page, Integer pageSize) {
        return page != null && page >= 1 && page <= 1000000 && pageSize != null && pageSize >= 1 && pageSize <= 100;
    }

    private String validId(String id) {
        try {
            if (id == null || !id.matches("[1-9][0-9]{0,18}") || Long.parseLong(id) <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
    }

    private void decorate(MemberManagementVO memberVO) {
        memberVO.setStatusDesc(Integer.valueOf(1).equals(memberVO.getStatus()) ? "启用"
                : Integer.valueOf(0).equals(memberVO.getStatus()) ? "禁用" : "未知状态");
    }
}
