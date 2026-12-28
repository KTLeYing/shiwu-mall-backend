package com.shiwu.mall.search.mapper;

import java.util.List;

import com.shiwu.mall.search.dto.request.SearchHotSaveRequest;
import com.shiwu.mall.search.dto.vo.SearchHotVO;
import com.shiwu.mall.search.dto.vo.SearchKeywordVO;
import com.shiwu.mall.search.dto.vo.SearchSuggestionVO;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 搜索投影、历史及热门词全部数据库访问
 */
@Mapper
public interface SearchMapper {

    /**
     * 最多十件当前可见商品联想
     */
    List<SearchSuggestionVO> suggest(@Param("pattern") String pattern, @Param("categoryIds") List<String> categoryIds);

    /**
     * 最多十条启用热门词
     */
    List<SearchKeywordVO> hot();

    /**
     * 当前会员最近十条历史
     */
    List<SearchKeywordVO> history(@Param("memberId") String memberId);

    /**
     * 当前读查询已有规范化搜索词
     */
    String historyId(@Param("memberId") String memberId, @Param("keyword") String keyword);

    /**
     * 插入历史记录
     */
    int insertHistory(@Param("id") String id, @Param("memberId") String memberId, @Param("keyword") String keyword);

    /**
     * 刷新已有历史时间
     */
    int touchHistory(@Param("memberId") String memberId, @Param("id") String id);

    /**
     * 查询超出十条的历史
     */
    List<String> overflow(@Param("memberId") String memberId);

    /**
     * 按会员归属删除历史
     */
    int removeHistory(@Param("memberId") String memberId, @Param("id") String id);

    /**
     * 清空当前会员历史
     */
    int clearHistory(@Param("memberId") String memberId);

    /**
     * 热门词写操作共用持久化父锁
     */
    String lockHot();

    /**
     * 锁后读取热门词总数
     */
    long hotCount();

    /**
     * 后台最多一百条热门词
     */
    List<SearchHotVO> hotList(@Param("pattern") String pattern, @Param("status") Integer status);

    /**
     * 当前读读取已有热词及版本
     */
    SearchHotVO lockedHot(@Param("id") String id);

    /**
     * 新增热门词
     */
    int insertHot(@Param("id") String id, @Param("input") SearchHotSaveRequest input, @Param("operator") String operator);

    /**
     * 版本条件更新热门词
     */
    int updateHot(@Param("input") SearchHotSaveRequest input, @Param("operator") String operator);

    /**
     * 版本条件删除热门词
     */
    int deleteHot(@Param("id") String id, @Param("version") Integer version);
}
