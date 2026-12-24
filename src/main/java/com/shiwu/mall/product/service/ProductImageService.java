package com.shiwu.mall.product.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.product.dto.vo.ImageVO;
import com.shiwu.mall.product.entity.ProductImage;
import com.shiwu.mall.product.exception.ProductErrorCode;
import com.shiwu.mall.product.mapper.ProductMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 校验并保存商品图片，使用共享数据库避免多 Pod 本地磁盘不一致
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductImageService {

    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final ProductMapper productMapper;

    /**
     * 按图片真实格式和尺寸校验，重编码后保存以移除原始附加内容
     */
    @Transactional
    public ImageVO upload(MultipartFile file, String operatorId) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new BusinessException(ProductErrorCode.IMAGE_INVALID);
        }
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(file.getBytes()))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new BusinessException(ProductErrorCode.IMAGE_INVALID);
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("jpeg") && !format.equals("png")) {
                    throw new BusinessException(ProductErrorCode.IMAGE_INVALID);
                }
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 12000 || height > 12000 || (long) width * height > 24000000) {
                    throw new BusinessException(ProductErrorCode.IMAGE_INVALID);
                }
                BufferedImage image = reader.read(0);
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(image, format, output) || output.size() > MAX_BYTES) {
                    throw new BusinessException(ProductErrorCode.IMAGE_INVALID);
                }
                String imageId = Long.toString(IdGenerator.nextId());
                productMapper.insertImage(imageId, format.equals("jpeg") ? "image/jpeg" : "image/png", output.toByteArray(), operatorId);
                ImageVO imageVO = new ImageVO();
                imageVO.setId(imageId);
                imageVO.setUrl("/api/admin/product/image/" + imageId);
                log.info("[商品图片处理]图片上传完成, imageId={}, bytes={}, operatorId={}", imageId, output.size(), operatorId);
                return imageVO;
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            log.warn("[商品图片处理]图片解析失败, operatorId={}", operatorId);
            throw new BusinessException(ProductErrorCode.IMAGE_INVALID);
        }
    }

    /**
     * 读取已经校验的共享图片内容
     */
    public ProductImage image(String imageId) {
        ProductImage image = productMapper.image(imageId);
        if (image == null) {
            throw new BusinessException(ProductErrorCode.IMAGE_NOT_FOUND);
        }
        return image;
    }
}
