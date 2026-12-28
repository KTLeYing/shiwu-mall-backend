package com.shiwu.mall.search.service;

import java.util.List;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import com.shiwu.mall.product.dto.vo.CategoryVO;
import com.shiwu.mall.product.service.ProductService;
import com.shiwu.mall.search.dto.vo.SearchKeywordVO;
import com.shiwu.mall.search.dto.vo.SearchSuggestionVO;
import com.shiwu.mall.search.exception.SearchErrorCode;
import com.shiwu.mall.search.mapper.SearchMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 提供公开搜索投影和共享会员锁保护的最近十条搜索历史
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SearchService {

    private final SearchMapper searchMapper;
    private final MemberResourceMapper memberResourceMapper;
    private final ProductService productService;

    /**
     * 空词不联想，仅投影当前完整分类链可见商品
     */
    public List<SearchSuggestionVO> suggest(String keyword) {
        String normalized = SearchValidation.keyword(keyword, true);
        if (normalized.isEmpty()) {
            return List.of();
        }
        List<String> categoryIds = productService.categories(true).stream().map(CategoryVO::getId).toList();
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        return searchMapper.suggest(SearchValidation.like(normalized), categoryIds);
    }

    /**
     * 返回前十条运营启用热词
     */
    public List<SearchKeywordVO> hot() {
        return searchMapper.hot();
    }

    /**
     * 返回当前会员最近十条历史
     */
    public List<SearchKeywordVO> history(String memberId) {
        return searchMapper.history(memberId);
    }

    /**
     * 同词刷新时间，并在同一事务内裁剪至十条
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void saveHistory(String memberId, String keyword) {
        String normalized = SearchValidation.keyword(keyword, false);
        lockMember(memberId);
        String id = searchMapper.historyId(memberId, normalized);
        if (id == null) {
            searchMapper.insertHistory(Long.toString(IdGenerator.nextId()), memberId, normalized);
        } else {
            searchMapper.touchHistory(memberId, id);
        }
        for (String overflowId : searchMapper.overflow(memberId)) {
            searchMapper.removeHistory(memberId, overflowId);
        }
        log.info("[搜索历史处理]保存搜索历史完成, memberId={}", memberId);
    }

    /**
     * 幂等删除本人历史，不能删除其他会员记录
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeHistory(String memberId, String id) {
        SearchValidation.id(id);
        lockMember(memberId);
        searchMapper.removeHistory(memberId, id);
        log.info("[搜索历史处理]移除搜索历史完成, memberId={}, historyId={}", memberId, id);
    }

    /**
     * 清空与新增共享会员父锁
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void clearHistory(String memberId) {
        lockMember(memberId);
        searchMapper.clearHistory(memberId);
        log.info("[搜索历史处理]清空搜索历史完成, memberId={}", memberId);
    }

    private void lockMember(String memberId) {
        if (memberResourceMapper.lockMember(memberId) == null) {
            throw new BusinessException(SearchErrorCode.MEMBER_NOT_FOUND);
        }
    }
}
