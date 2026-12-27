package com.shiwu.mall.product;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.product.dto.request.BannerSaveRequest;
import com.shiwu.mall.product.dto.request.CategorySaveRequest;
import com.shiwu.mall.product.dto.request.ProductQueryRequest;
import com.shiwu.mall.product.dto.request.ProductSaveRequest;
import com.shiwu.mall.product.dto.request.ProductSkuRequest;
import com.shiwu.mall.product.dto.request.ProductSpecificationRequest;
import com.shiwu.mall.product.dto.request.ProductStatusRequest;
import com.shiwu.mall.product.dto.request.ResourceDeleteRequest;
import com.shiwu.mall.product.dto.vo.BannerVO;
import com.shiwu.mall.product.dto.vo.CategoryVO;
import com.shiwu.mall.product.dto.vo.ImageVO;
import com.shiwu.mall.product.dto.vo.ProductPageVO;
import com.shiwu.mall.product.dto.vo.ProductVO;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.product.service.ProductImageService;
import com.shiwu.mall.product.service.ProductService;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证商品发布、多图限制、事务回滚、并发编辑和真实 HTTP 权限边界
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.sql.init.schema-locations=classpath:db/authentication_schema.sql,classpath:db/product_schema.sql,classpath:db/trade_schema.sql,classpath:db/refund_schema.sql",
        "spring.sql.init.data-locations=classpath:db/authentication_init.sql,classpath:db/product_init.sql"
})
class ProductIntegrationTests {

    @LocalServerPort
    private int port;

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductImageService productImageService;

    /**
     * 测试夹具用于构造预占边界，业务代码仍全部通过 Mapper 访问
     */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    @Qualifier("adminSessionRepository")
    private RedisIndexedSessionRepository sessionRepository;

    private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);

    private final HttpClient admin = HttpClient.newBuilder().cookieHandler(cookies).build();

    private final HttpClient guest = HttpClient.newHttpClient();

    /**
     * 原默认规格标识保持不变，多规格切换保留历史行并拒绝旧协议覆盖
     */
    @Test
    void defaultSkuSurvivesLegacyEditsAndMultiSkuSwitchRetainsHistory() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        String productId = productService.save(input, "test");
        String defaultId = productService.detail(productId, false).getSkuId();
        input.setId(productId);
        input.setPrice(1599);
        productService.save(input, "test");
        assertThat(productService.detail(productId, false).getSkuId()).isEqualTo(defaultId);
        input.setVersion(1);
        input.setSpecifications(List.of(specification("颜色", "红色", "蓝色")));
        input.setSkus(List.of(sku(null, List.of("红色"), 2000, 3), sku(null, List.of("蓝色"), 3000, 4)));
        productService.save(input, "test");
        ProductVO productVO = productService.detail(productId, false);
        assertThat(productVO.getSkus()).hasSize(3);
        assertThat(productVO.getSkus().stream().filter(sku -> sku.getId().equals(defaultId)).findFirst().orElseThrow().getStatus()).isZero();
        assertThat(productVO.getSkuId()).isNotEqualTo(defaultId);
        assertThat(productVO.getPrice()).isEqualTo(2000);
        assertThat(productVO.getMaxPrice()).isEqualTo(3000);
        assertThat(productVO.getTotalStock()).isEqualTo(7L);
        input.setSpecifications(null);
        input.setSkus(null);
        input.setVersion(2);
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SPECIFICATION_INVALID);
        assertThat(productService.detail(productId, false).getVersion()).isEqualTo(2);
    }

    /**
     * 重复值、重复组合、越权标识和已有标识改绑均不能写入
     */
    @Test
    void specificationsRejectDuplicatesForeignIdsAndCombinationRebinding() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        input.setSpecifications(List.of(specification("颜色", "红色", " 红色 ")));
        input.setSkus(List.of(sku(null, List.of("红色"), 100, 1)));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SPECIFICATION_INVALID);
        input.setSpecifications(List.of(specification("颜色", "红色", "蓝色")));
        input.setSkus(List.of(sku(null, List.of("红色"), 100, 1), sku(null, List.of(" 红色 "), 200, 2)));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SPECIFICATION_INVALID);
        input.setSkus(List.of(sku(null, List.of("红色"), 100, 1), sku(null, List.of("蓝色"), 200, 2)));
        String productId = productService.save(input, "test");
        ProductVO detail = productService.detail(productId, false);
        input.setId(productId);
        input.setSkus(List.of(sku(detail.getSkus().get(0).getId(), List.of("蓝色"), 100, 1)));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SKU_ID_INVALID);
        input.setSkus(List.of(sku("9223372036854775806", List.of("红色"), 100, 1)));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SKU_ID_INVALID);
        assertThat(productService.detail(productId, false).getVersion()).isZero();
    }

    /**
     * 规格停用遇到预占时回滚整次编辑，释放后缺失规格仅停用且 H5 隐藏
     */
    @Test
    void omittedHeldSkuCannotBeDisabledAndHistoryIsNeverDeleted() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        input.setStatus("ON_SALE");
        input.setSpecifications(List.of(specification("尺寸", "大", "小")));
        input.setSkus(List.of(sku(null, List.of("大"), 100, 2), sku(null, List.of("小"), 200, 3)));
        String productId = productService.save(input, "test");
        ProductVO before = productService.detail(productId, false);
        String heldId = before.getSkus().get(1).getId();
        jdbcTemplate.update("UPDATE shiwu_product_sku SET reserved_stock=1 WHERE id=?", heldId);
        input.setId(productId);
        input.setSkus(List.of(sku(before.getSkus().get(0).getId(), List.of("大"), 999, 2)));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SKU_HELD);
        assertThat(productService.detail(productId, false).getPrice()).isEqualTo(100);
        assertThat(productService.detail(productId, false).getVersion()).isZero();
        jdbcTemplate.update("UPDATE shiwu_product_sku SET reserved_stock=0 WHERE id=?", heldId);
        productService.save(input, "test");
        assertThat(productService.detail(productId, false).getSkus()).hasSize(2);
        assertThat(productService.detail(productId, true).getSkus()).hasSize(1);
    }

    /**
     * 列表按启用规格最低价筛选且一商品一行，库存汇总允许超过整型上界
     */
    @Test
    void multiSkuPriceFilteringDoesNotDuplicateProductsOrOverflowStock() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        input.setStatus("ON_SALE");
        input.setSpecifications(List.of(specification("颜色", "红", "蓝", "绿")));
        input.setSkus(List.of(sku(null, List.of("红"), 100, 1000000000),
                sku(null, List.of("蓝"), 200, 1000000000), sku(null, List.of("绿"), 300, 1000000000)));
        String id = productService.save(input, "test");
        ProductQueryRequest query = new ProductQueryRequest();
        query.setKeyword(input.getName());
        query.setMaxPrice(150);
        ProductPageVO pageVO = productService.page(query, true);
        assertThat(pageVO.getTotal()).isEqualTo(1);
        assertThat(pageVO.getRecords()).extracting(ProductVO::getId).containsExactly(id);
        assertThat(pageVO.getRecords().get(0).getTotalStock()).isEqualTo(3000000000L);
        assertThat(pageVO.getRecords().get(0).getStock()).isEqualTo(Integer.MAX_VALUE);
        query.setMinPrice(150);
        query.setMaxPrice(null);
        assertThat(productService.page(query, true).getTotal()).isZero();
    }

    /**
     * 多维组合使用长度前缀避免分隔符碰撞，改名新增行并准确标识历史定义
     */
    @Test
    void multiDimensionKeysRemainUnambiguousAndRenamedDefinitionsRetireOldRows() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        input.setStatus("ON_SALE");
        input.setSpecifications(List.of(specification("颜色", "a:b", "a"), specification("尺寸", "c", "b:c")));
        input.setSkus(List.of(sku(null, List.of("a:b", "c"), 100, 1), sku(null, List.of("a", "b:c"), 200, 2)));
        String id = productService.save(input, "test");
        ProductVO before = productService.detail(id, false);
        assertThat(before.getSkus()).hasSize(2);
        assertThat(before.getSkus()).allMatch(row -> Boolean.TRUE.equals(row.getCurrentDefinition()));
        input.setId(id);
        input.getSpecifications().get(0).setName("款式");
        productService.save(input, "test");
        ProductVO renamed = productService.detail(id, false);
        assertThat(renamed.getSkus()).hasSize(4);
        assertThat(renamed.getSkus().stream().filter(row -> Boolean.TRUE.equals(row.getCurrentDefinition())).toList()).hasSize(2);
        assertThat(productService.detail(id, true).getSkus()).hasSize(2);
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.VERSION_CONFLICT);
        assertThat(productService.detail(id, false).getVersion()).isEqualTo(1);
    }

    /**
     * 维度数量、组合总容量与全停用请求都在写入前拒绝
     */
    @Test
    void specificationCapacityAndEnabledSkuLimitsAreEnforced() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        List<String> ten = List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10");
        input.setSpecifications(List.of(specification("甲", ten.toArray(String[]::new)),
                specification("乙", ten.toArray(String[]::new)), specification("丙", "1", "2")));
        input.setSkus(List.of(sku(null, List.of("1", "1", "1"), 100, 1)));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SPECIFICATION_INVALID);
        input.setSpecifications(List.of(specification("甲", "1"), specification("乙", "1"),
                specification("丙", "1"), specification("丁", "1")));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SPECIFICATION_INVALID);
        input.setSpecifications(List.of());
        ProductSkuRequest disabled = sku(null, List.of(), 100, 1);
        disabled.setStatus(0);
        input.setSkus(List.of(disabled));
        assertCode(() -> productService.save(input, "test"), ProductErrorCode.SPECIFICATION_INVALID);
    }

    private ProductSpecificationRequest specification(String name, String... values) {
        ProductSpecificationRequest specification = new ProductSpecificationRequest();
        specification.setName(name);
        specification.setValues(List.of(values));
        return specification;
    }

    private ProductSkuRequest sku(String id, List<String> values, int price, int stock) {
        ProductSkuRequest sku = new ProductSkuRequest();
        sku.setId(id);
        sku.setSpecValues(values);
        sku.setPrice(price);
        sku.setStock(stock);
        return sku;
    }

    /**
     * 仅清理本测试创建的会话，避免污染共享 Redis
     */
    @AfterEach
    void cleanupSessions() {
        cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals("SHIWU_ADMIN_SESSION"))
                .forEach(cookie -> sessionRepository.deleteById(new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8)));
    }

    /**
     * 保存十张图成功，十一张、重复图片或零张图均不能写入
     */
    @Test
    void enforcesImageCountAndPreservesImageOrder() throws Exception {
        List<String> imageIds = new ArrayList<>();
        for (int index = 0; index < 11; index++) {
            imageIds.add(upload());
        }
        ProductSaveRequest input = product(imageIds.subList(0, 10));
        String productId = productService.save(input, "test");
        ProductVO detail = productService.detail(productId, false);
        assertThat(detail.getImages()).extracting(ImageVO::getId).containsExactlyElementsOf(imageIds.subList(0, 10));
        assertThat(detail.getCoverId()).isEqualTo(imageIds.get(0));
        assertThat(detail.getPrice()).isEqualTo(1299);
        input.setId(productId);
        input.setVersion(detail.getVersion());
        for (List<String> invalid : List.of(imageIds, List.of(imageIds.get(0), imageIds.get(0)), List.<String>of())) {
            input.setImageIds(invalid);
            assertCode(() -> productService.save(input, "test"), ProductErrorCode.IMAGE_COUNT_INVALID);
        }
        assertThat(productService.detail(productId, false).getImages()).hasSize(10);
    }

    /**
     * 损坏内容和超限大小的图片均被拒绝
     */
    @Test
    void rejectsFakeAndOversizedImages() {
        assertCode(() -> productImageService.upload(new MockMultipartFile("file", "fake.png", "image/png", "not an image".getBytes(StandardCharsets.UTF_8)), "test"), ProductErrorCode.IMAGE_INVALID);
        assertCode(() -> productImageService.upload(new MockMultipartFile("file", "huge.png", "image/png", new byte[5 * 1024 * 1024 + 1]), "test"), ProductErrorCode.IMAGE_INVALID);
    }

    /**
     * 公开列表、详情和图片随上下架及分类启停同步变化
     */
    @Test
    void storefrontVisibilityFollowsProductAndAncestorCategoryStatus() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        String productId = productService.save(input, "test");
        String imageId = input.getImageIds().get(0);
        assertCode(() -> productService.detail(productId, true), ProductErrorCode.PRODUCT_NOT_FOUND);
        assertCode(() -> productService.requirePublicImage(imageId), ProductErrorCode.IMAGE_NOT_FOUND);
        ProductStatusRequest status = new ProductStatusRequest();
        status.setId(productId);
        status.setVersion(0);
        status.setStatus("ON_SALE");
        productService.changeStatus(status, "test");
        assertThat(productService.detail(productId, true).getId()).isEqualTo(productId);
        productService.requirePublicImage(imageId);
        CategorySaveRequest category = categoryInput("parent_" + UUID.randomUUID());
        String parentId = productService.saveCategory(category, "test");
        CategoryVO leaf = productService.categories(false).stream().filter(item -> item.getId().equals(input.getCategoryId())).findFirst().orElseThrow();
        CategorySaveRequest move = categoryInput(leaf.getName());
        move.setId(leaf.getId());
        move.setParentId(parentId);
        move.setVersion(leaf.getVersion());
        productService.saveCategory(move, "test");
        category.setId(parentId);
        category.setStatus(0);
        productService.saveCategory(category, "test");
        assertCode(() -> productService.detail(productId, true), ProductErrorCode.PRODUCT_NOT_FOUND);
        assertCode(() -> productService.requirePublicImage(imageId), ProductErrorCode.IMAGE_NOT_FOUND);
        ProductQueryRequest query = new ProductQueryRequest();
        query.setKeyword(input.getName());
        assertThat(productService.page(query, true).getTotal()).isZero();
    }

    /**
     * 过期版本编辑不能覆盖新价格、库存和图片
     */
    @Test
    void optimisticVersionRejectsStaleWritesAndRollsBackSkuChanges() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        String id = productService.save(input, "test");
        input.setId(id);
        input.setPrice(1999);
        productService.save(input, "first");
        input.setPrice(2999);
        assertCode(() -> productService.save(input, "second"), ProductErrorCode.VERSION_CONFLICT);
        assertThat(productService.detail(id, false).getPrice()).isEqualTo(1999);
        assertThat(productService.detail(id, false).getVersion()).isEqualTo(1);
    }

    /**
     * 两个并发编辑只有一个版本更新成功，默认 SKU 价格与胜出请求保持一致
     */
    @Test
    void concurrentEditsHaveExactlyOneWinner() throws Exception {
        ProductSaveRequest initial = product(List.of(upload()));
        initial.setId(productService.save(initial, "test"));
        ProductSaveRequest first = new ProductSaveRequest();
        ProductSaveRequest second = new ProductSaveRequest();
        BeanUtils.copyProperties(initial, first);
        BeanUtils.copyProperties(initial, second);
        first.setPrice(2100);
        second.setPrice(3100);
        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(() -> saveCode(first));
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(() -> saveCode(second));
        assertThat(List.of(one.get(), two.get())).containsExactlyInAnyOrder(0, 50009);
        ProductVO productVO = productService.detail(initial.getId(), false);
        assertThat(productVO.getVersion()).isEqualTo(1);
        assertThat(productVO.getPrice()).isIn(2100, 3100);
        assertThat(productVO.getImages()).hasSize(1);
    }

    /**
     * 在并发任务中返回业务处理结果
     */
    private int saveCode(ProductSaveRequest input) {
        try {
            productService.save(input, "concurrent-test");
            return 0;
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    /**
     * 有效的分类结构、同级重名和关联删除限制由后端保证
     */
    @Test
    void categoriesRejectCyclesDuplicateNamesAndDeletionWhenUsed() throws Exception {
        CategorySaveRequest parent = categoryInput("tree_" + UUID.randomUUID());
        String parentId = productService.saveCategory(parent, "test");
        assertCode(() -> productService.saveCategory(parent, "test"), ProductErrorCode.CATEGORY_NAME_EXISTS);
        CategorySaveRequest child = categoryInput("child_" + UUID.randomUUID());
        child.setParentId(parentId);
        String childId = productService.saveCategory(child, "test");
        parent.setId(parentId);
        parent.setParentId(childId);
        assertCode(() -> productService.saveCategory(parent, "test"), ProductErrorCode.CATEGORY_CYCLE);
        ResourceDeleteRequest delete = new ResourceDeleteRequest();
        delete.setId(parentId);
        assertCode(() -> productService.deleteCategory(delete, "test"), ProductErrorCode.CATEGORY_IN_USE);
    }

    /**
     * 访客不能访问后台，普通运营没有商品维护权限，写请求必须携带 CSRF
     */
    @Test
    void managementAndUploadRequireAuthenticationPermissionAndCsrf() throws Exception {
        assertThat(get(guest, "/api/admin/product/page").statusCode()).isEqualTo(401);
        login("operator");
        assertThat(get(admin, "/api/admin/product/page").statusCode()).isEqualTo(403);
        String token = csrf();
        assertThat(post("/api/admin/product/save", "{}", token).statusCode()).isEqualTo(403);
        login("test_super");
        assertThat(post("/api/admin/product/save", "{}", null).statusCode()).isEqualTo(403);
    }

    /**
     * 通过真实 HTTP 完成上传、发布、匿名详情读取和下架后不可见
     */
    @Test
    void realHttpFlowSupportsMultipartUploadAndStorefrontBrowsing() throws Exception {
        login("test_super");
        String token = csrf();
        String boundary = "shiwu" + UUID.randomUUID();
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        payload.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"product.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        payload.write(png());
        payload.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpResponse<String> upload = admin.send(HttpRequest.newBuilder(uri("/api/admin/product/image/upload"))
                .header("X-CSRF-TOKEN", token).header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(payload.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
        JSONObject image = success(upload).getJSONObject("data");
        assertThat(image.getString("url")).startsWith("/api/admin/product/image/");
        ProductSaveRequest input = product(List.of(image.getString("id")));
        JSONObject save = new JSONObject().put("categoryId", input.getCategoryId()).put("name", input.getName())
                .put("description", "真实接口联调详情").put("price", 1299).put("stock", 10).put("status", "ON_SALE")
                .put("imageIds", new JSONArray().put(image.getString("id")));
        String productId = success(post("/api/admin/product/save", save.toString(), token)).getString("data");
        JSONObject detail = success(get(guest, "/api/h5/product/detail/" + productId)).getJSONObject("data");
        assertThat(detail.getString("createTime")).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(detail.getString("updateTime")).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(detail.getInt("price")).isEqualTo(1299);
        String imageUrl = detail.getJSONArray("images").getJSONObject(0).getString("url");
        assertThat(get(guest, imageUrl).headers().firstValue("Content-Type").orElse("")).startsWith("image/png");
        success(post("/api/admin/product/change-status", new JSONObject().put("id", productId).put("status", "OFF_SALE").put("version", 0).toString(), token));
        assertThat(new JSONObject(get(guest, "/api/h5/product/detail/" + productId).body()).getInt("code")).isEqualTo(50000);
    }

    /**
     * 轮播只展示有效商品，引用期间阻止删除商品
     */
    @Test
    void bannerVisibilityAndReferencesFollowProductLifecycle() throws Exception {
        ProductSaveRequest input = product(List.of(upload()));
        input.setStatus("ON_SALE");
        String productId = productService.save(input, "test");
        BannerSaveRequest banner = new BannerSaveRequest();
        banner.setTitle("首页轮播");
        banner.setImageId(input.getImageIds().get(0));
        banner.setProductId(productId);
        String bannerId = productService.saveBanner(banner, "test");
        assertThat(productService.banners(true)).extracting(BannerVO::getId).contains(bannerId);
        ProductStatusRequest status = new ProductStatusRequest();
        status.setId(productId);
        status.setStatus("OFF_SALE");
        productService.changeStatus(status, "test");
        assertThat(productService.banners(true)).extracting(BannerVO::getId).doesNotContain(bannerId);
        assertCode(() -> productService.requirePublicImage(banner.getImageId()), ProductErrorCode.IMAGE_NOT_FOUND);
        ResourceDeleteRequest delete = new ResourceDeleteRequest();
        delete.setId(productId);
        delete.setVersion(1);
        assertCode(() -> productService.delete(delete, "test"), ProductErrorCode.PRODUCT_IN_USE);
    }

    /**
     * 创建独立分类和商品测试输入
     */
    private ProductSaveRequest product(List<String> imageIds) {
        ProductSaveRequest input = new ProductSaveRequest();
        input.setCategoryId(productService.saveCategory(categoryInput("分类_" + UUID.randomUUID()), "test"));
        input.setName("商品_" + UUID.randomUUID());
        input.setDescription("商品详情");
        input.setPrice(1299);
        input.setStock(10);
        input.setImageIds(imageIds);
        return input;
    }

    /**
     * 创建独立顶级分类输入
     */
    private CategorySaveRequest categoryInput(String name) {
        CategorySaveRequest input = new CategorySaveRequest();
        input.setName(name);
        return input;
    }

    /**
     * 上传真实 PNG 图片到共享存储
     */
    private String upload() throws Exception {
        return productImageService.upload(new MockMultipartFile("file", "product.png", "image/png", png()), "test").getId();
    }

    /**
     * 生成有效图片，避免测试依赖外部资源
     */
    private byte[] png() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB), "png", output);
        return output.toByteArray();
    }

    /**
     * 断言模块业务错误码
     */
    private void assertCode(Runnable action, ProductErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }

    /**
     * 使用测试账号登录并保持浏览器 Cookie
     */
    private void login(String username) throws Exception {
        String token = csrf();
        success(post("/api/admin/auth/login", new JSONObject().put("username", username).put("password", "TestOnlyPassword!23").toString(), token));
    }

    /**
     * 获取当前会话的 CSRF 令牌
     */
    private String csrf() throws Exception {
        return success(get(admin, "/api/admin/auth/csrf")).getJSONObject("data").getString("token");
    }

    /**
     * 发送真实 JSON 写请求
     */
    private HttpResponse<String> post(String path, String body, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json");
        if (token != null) {
            request.header("X-CSRF-TOKEN", token);
        }
        return admin.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * 发送真实 GET 请求
     */
    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * 构造当前随机端口地址
     */
    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    /**
     * 校验成功 HTTP 和业务响应
     */
    private JSONObject success(HttpResponse<String> result) throws Exception {
        assertThat(result.statusCode()).withFailMessage(result.body()).isEqualTo(200);
        JSONObject body = new JSONObject(result.body());
        assertThat(body.getInt("code")).withFailMessage(result.body()).isZero();
        return body;
    }
}
