package com.shiwu.mall.product.mapper;

import java.util.List;
import com.shiwu.mall.product.dto.request.BannerSaveRequest;
import com.shiwu.mall.product.dto.request.CategorySaveRequest;
import com.shiwu.mall.product.dto.request.ProductQueryRequest;
import com.shiwu.mall.product.dto.request.ProductSaveRequest;
import com.shiwu.mall.product.dto.request.ProductStatusRequest;
import com.shiwu.mall.product.dto.request.ResourceDeleteRequest;
import com.shiwu.mall.product.dto.vo.BannerVO;
import com.shiwu.mall.product.dto.vo.CategoryVO;
import com.shiwu.mall.product.dto.vo.ImageVO;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.entity.ProductImage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 统一维护分类、商品、默认 SKU、图片和轮播图的数据库访问
 */
@Mapper
public interface ProductMapper {

    /**
     * 查询分类列表
     */
    List<CategoryVO> categories();

    /**
     * 按稳定顺序锁定分类树，避免并发调整造成循环
     */
    List<CategoryVO> lockCategories();

    /**
     * 锁定商品，协调上下架、删除与轮播引用
     */
    String lockProduct(@Param("id") String id);

    /**
     * 按主键加锁分类，协调分类和商品写操作
     */
    CategoryVO lockCategory(@Param("id") String id);

    /**
     * 保存新增分类
     */
    int insertCategory(@Param("id") String id, @Param("input") CategorySaveRequest input, @Param("operator") String operator);

    /**
     * 按版本更新分类
     */
    int updateCategory(@Param("input") CategorySaveRequest input, @Param("operator") String operator);

    /**
     * 查询分类关联商品及子分类数量
     */
    long categoryUsage(@Param("id") String id);

    /**
     * 按版本删除分类
     */
    int deleteCategory(@Param("input") ResourceDeleteRequest input);

    /**
     * 分页查询商品基础信息，不读取二进制图片
     */
    List<ProductVO> page(@Param("input") ProductQueryRequest input, @Param("categoryIds") List<String> categoryIds,
            @Param("publicOnly") boolean publicOnly, @Param("offset") long offset);

    /**
     * 查询符合筛选条件的商品总数
     */
    long count(@Param("input") ProductQueryRequest input, @Param("categoryIds") List<String> categoryIds,
            @Param("publicOnly") boolean publicOnly);

    /**
     * 查询商品详情
     */
    ProductVO detail(@Param("id") String id);

    /**
     * 写入新商品
     */
    int insertProduct(@Param("id") String id, @Param("input") ProductSaveRequest input, @Param("operator") String operator);

    /**
     * 按版本更新商品
     */
    int updateProduct(@Param("input") ProductSaveRequest input, @Param("operator") String operator);

    /**
     * 按版本修改商品状态
     */
    int changeStatus(@Param("input") ProductStatusRequest input, @Param("operator") String operator);

    /**
     * 按版本删除已下架商品
     */
    int deleteProduct(@Param("input") ResourceDeleteRequest input);

    /**
     * 删除商品默认 SKU
     */
    int deleteSku(@Param("id") String id);

    /**
     * 查询商品仍持有的预占库存，不依赖交易表
     */
    long reservedStock(@Param("id") String id);

    /**
     * 商品锁后查询仍可退款的已确认预占，不反向锁定订单
     */
    long refundableReservations(@Param("id") String id);

    /**
     * 查询图片标识是否全部存在
     */
    long countImages(@Param("ids") List<String> ids);

    /**
     * 保存校验后的图片内容
     */
    int insertImage(@Param("id") String id, @Param("contentType") String contentType,
            @Param("content") byte[] content, @Param("operator") String operator);

    /**
     * 根据标识读取图片二进制内容
     */
    ProductImage image(@Param("id") String id);

    /**
     * 判断图片是否被公开可见商品或轮播图引用
     */
    long publicImageUsage(@Param("id") String id, @Param("categoryIds") List<String> categoryIds);

    /**
     * 查询有序商品图片标识
     */
    List<ImageVO> gallery(@Param("id") String id);

    /**
     * 删除旧的商品图片关联
     */
    int deleteGallery(@Param("id") String id);

    /**
     * 保存商品图片顺序
     */
    int insertGallery(@Param("id") long id, @Param("productId") String productId, @Param("imageId") String imageId,
            @Param("sortOrder") int sortOrder, @Param("operator") String operator);

    /**
     * 查询轮播图列表
     */
    List<BannerVO> banners();

    /**
     * 保存新增轮播图
     */
    int insertBanner(@Param("id") String id, @Param("input") BannerSaveRequest input, @Param("operator") String operator);

    /**
     * 按版本更新轮播图
     */
    int updateBanner(@Param("input") BannerSaveRequest input, @Param("operator") String operator);

    /**
     * 按版本删除轮播图
     */
    int deleteBanner(@Param("input") ResourceDeleteRequest input);

    /**
     * 检查商品是否被轮播图引用
     */
    long bannerUsage(@Param("id") String id);
}
