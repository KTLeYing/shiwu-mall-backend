package com.shiwu.mall.operations.mapper;

import java.time.LocalDateTime;
import java.util.List;

import com.shiwu.mall.operations.dto.request.TopicSaveRequest;
import com.shiwu.mall.operations.dto.vo.TopicProductVO;
import com.shiwu.mall.operations.dto.vo.TopicVO;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 专题及有序商品关联数据库访问
 */
@Mapper
public interface TopicMapper {

    /**
     * 锁定全局总量父行
     */
    String lockTopics();

    /**
     * 锁后读取专题总数
     */
    long count();

    /**
     * 后台最多一百条专题
     */
    List<TopicVO> list(@Param("pattern") String pattern, @Param("status") Integer status);

    /**
     * 读取专题基础信息
     */
    TopicVO detail(@Param("id") String id);

    /**
     * 当前读锁定已存在专题
     */
    TopicVO locked(@Param("id") String id);

    /**
     * 读取有序关联并保留已删除商品
     */
    List<TopicProductVO> products(@Param("id") String id);

    /**
     * 投影最多三十件当前可售商品
     */
    List<TopicProductVO> productOptions(@Param("pattern") String pattern, @Param("categoryIds") List<String> categoryIds);

    /**
     * 校验选中商品存在
     */
    long productCount(@Param("ids") List<String> ids);

    /**
     * 插入专题
     */
    int insert(@Param("id") String id, @Param("input") TopicSaveRequest input, @Param("operator") String operator);

    /**
     * 版本条件更新专题
     */
    int update(@Param("input") TopicSaveRequest input, @Param("operator") String operator);

    /**
     * 按版本删除专题
     */
    int delete(@Param("id") String id, @Param("version") Integer version);

    /**
     * 替换前删除关联
     */
    int deleteProducts(@Param("id") String id);

    /**
     * 写入有序关联
     */
    int insertProduct(@Param("id") String id, @Param("topicId") String topicId, @Param("productId") String productId, @Param("sortOrder") int sortOrder, @Param("operator") String operator);

    /**
     * 读取前六条当前生效专题
     */
    List<TopicVO> publicList(@Param("now") LocalDateTime now);

    /**
     * 复查当前生效专题
     */
    TopicVO publicDetail(@Param("id") String id, @Param("now") LocalDateTime now);

}

