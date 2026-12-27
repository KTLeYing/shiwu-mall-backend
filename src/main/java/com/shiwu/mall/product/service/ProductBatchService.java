package com.shiwu.mall.product.service;

import java.util.ArrayList;
import java.util.List;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.product.dto.request.ProductBatchStatusRequest;
import com.shiwu.mall.product.dto.request.ProductStatusRequest;
import com.shiwu.mall.product.dto.vo.ProductBatchResultVO;
import com.shiwu.mall.product.exception.ProductErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 每个商品使用独立事务执行批量上下架并保留逐项结果
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ProductBatchService {

    private final ProductService productService;

    /**
     * 拒绝重复商品后逐项调用状态服务，复用版本校验与操作审计
     */
    public List<ProductBatchResultVO> changeStatus(ProductBatchStatusRequest input, String operatorId) {
        if (input.getItems().stream().map(item -> item.getId()).distinct().count() != input.getItems().size()) {
            throw new BusinessException(ProductErrorCode.BATCH_DUPLICATE);
        }
        List<ProductBatchResultVO> results = new ArrayList<>();
        for (var item : input.getItems()) {
            ProductBatchResultVO resultVO = new ProductBatchResultVO();
            resultVO.setId(item.getId());
            ProductStatusRequest statusRequest = new ProductStatusRequest();
            statusRequest.setId(item.getId());
            statusRequest.setVersion(item.getVersion());
            statusRequest.setStatus(input.getStatus());
            try {
                productService.changeStatus(statusRequest, operatorId);
                resultVO.setCode(0);
                resultVO.setMessage("成功");
            } catch (BusinessException exception) {
                resultVO.setCode(exception.getErrorCode().getCode());
                resultVO.setMessage(exception.getMessage());
            } catch (RuntimeException exception) {
                resultVO.setCode(-1);
                resultVO.setMessage("系统异常，请稍后重试");
                log.error("[商品批量处理]单项状态修改失败, productId={}, operatorId={}", item.getId(), operatorId, exception);
            }
            results.add(resultVO);
        }
        return results;
    }
}
