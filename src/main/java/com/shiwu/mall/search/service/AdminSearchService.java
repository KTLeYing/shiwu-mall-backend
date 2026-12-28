package com.shiwu.mall.search.service;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import com.shiwu.mall.admin.audit.annotation.AuditOperation;
import com.shiwu.mall.admin.enums.AdminAuditActionEnum;
import com.shiwu.mall.admin.enums.AdminAuditTargetEnum;
import com.shiwu.mall.admin.enums.AdminModuleEnum;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.search.dto.request.SearchHotDeleteRequest;
import com.shiwu.mall.search.dto.request.SearchHotSaveRequest;
import com.shiwu.mall.search.dto.vo.SearchHotVO;
import com.shiwu.mall.search.dto.vo.SearchOptionsVO;
import com.shiwu.mall.search.dto.vo.SearchStatusVO;
import com.shiwu.mall.search.enums.SearchStatusEnum;
import com.shiwu.mall.search.exception.SearchErrorCode;
import com.shiwu.mall.search.mapper.SearchMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 以持久化公共锁、唯一索引和版本保护多实例热门词管理
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AdminSearchService {

    private final SearchMapper searchMapper;

    /**
     * 返回模块状态枚举
     */
    @PreAuthorize("hasAuthority('search:read')")
    public SearchOptionsVO options() {
        SearchOptionsVO optionsVO = new SearchOptionsVO();
        optionsVO.setStatuses(Arrays.stream(SearchStatusEnum.values()).map(status -> {
            SearchStatusVO statusVO = new SearchStatusVO();
            statusVO.setCode(status.getCode());
            statusVO.setDesc(status.getDesc());
            statusVO.setValue(status.getValue());
            return statusVO;
        }).toList());
        return optionsVO;
    }

    /**
     * 查询最多一百条热门词并由枚举补齐状态描述
     */
    @PreAuthorize("hasAuthority('search:read')")
    public List<SearchHotVO> list(String keyword, Integer status) {
        validateStatus(status, true);
        List<SearchHotVO> items = searchMapper.hotList(SearchValidation.like(SearchValidation.keyword(keyword, true)), status);
        items.forEach(item -> item.setStatusDesc(Arrays.stream(SearchStatusEnum.values())
                .filter(value -> Objects.equals(item.getStatus(), value.getValue())).map(SearchStatusEnum::getDesc).findFirst().orElse("未知")));
        return items;
    }

    /**
     * 新增或更新热词，所有写共享父锁以保证总量和规范化唯一约束
     */
    @PreAuthorize("hasAuthority('search:write')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @AuditOperation(module = AdminModuleEnum.SEARCH, action = AdminAuditActionEnum.UPDATE,
            targetType = AdminAuditTargetEnum.SEARCH_HOT_KEYWORD, targetIdField = "id", summary = "保存搜索热门词", resolveSaveAction = true)
    public String save(SearchHotSaveRequest input, String operatorId) {
        if (input == null || input.getSortOrder() == null) {
            throw new BusinessException(SearchErrorCode.INVALID_REQUEST);
        }
        input.setKeyword(SearchValidation.keyword(input.getKeyword(), false));
        validateStatus(input.getStatus(), false);
        lockHot();
        String id = input.getId();
        try {
            if (id == null || id.isBlank()) {
                if (searchMapper.hotCount() >= 100) {
                    throw new BusinessException(SearchErrorCode.HOT_LIMIT);
                }
                id = Long.toString(IdGenerator.nextId());
                searchMapper.insertHot(id, input, operatorId);
            } else {
                locked(id, input.getVersion());
                changed(searchMapper.updateHot(input, operatorId));
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(SearchErrorCode.KEYWORD_EXISTS);
        }
        log.info("[搜索热门词处理]保存热门词完成, hotId={}, operatorId={}", id, operatorId);
        return id;
    }

    /**
     * 按版本删除热门词并记录审计
     */
    @PreAuthorize("hasAuthority('search:write')")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @AuditOperation(module = AdminModuleEnum.SEARCH, action = AdminAuditActionEnum.DELETE,
            targetType = AdminAuditTargetEnum.SEARCH_HOT_KEYWORD, targetIdField = "id", summary = "删除搜索热门词")
    public void delete(SearchHotDeleteRequest input, String operatorId) {
        if (input == null) {
            throw new BusinessException(SearchErrorCode.INVALID_REQUEST);
        }
        lockHot();
        locked(input.getId(), input.getVersion());
        changed(searchMapper.deleteHot(input.getId(), input.getVersion()));
        log.info("[搜索热门词处理]删除热门词完成, hotId={}, operatorId={}", input.getId(), operatorId);
    }

    private void lockHot() {
        if (searchMapper.lockHot() == null) {
            throw new IllegalStateException("搜索模块锁行尚未初始化");
        }
    }

    private void locked(String id, Integer version) {
        SearchValidation.id(id);
        if (version == null || version < 0) {
            throw new BusinessException(SearchErrorCode.INVALID_REQUEST);
        }
        SearchHotVO hotVO = searchMapper.lockedHot(id);
        if (hotVO == null) {
            throw new BusinessException(SearchErrorCode.HOT_NOT_FOUND);
        }
        if (!Objects.equals(hotVO.getVersion(), version)) {
            throw new BusinessException(SearchErrorCode.VERSION_CONFLICT);
        }
    }

    private void changed(int count) {
        if (count != 1) {
            throw new BusinessException(SearchErrorCode.VERSION_CONFLICT);
        }
    }

    private void validateStatus(Integer status, boolean optional) {
        if (!(optional && status == null) && !Objects.equals(status, 0) && !Objects.equals(status, 1)) {
            throw new BusinessException(SearchErrorCode.INVALID_REQUEST);
        }
    }
}
