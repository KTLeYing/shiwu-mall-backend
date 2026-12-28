package com.shiwu.mall.search.service;

import java.util.Locale;
import java.util.regex.Pattern;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.search.exception.SearchErrorCode;

/**
 * 维护搜索词规范化及参数边界
 */
public final class SearchValidation {

    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}\\uFEFF]+", Pattern.UNICODE_CHARACTER_CLASS);

    private SearchValidation() {
    }

    /**
     * 合并 Unicode 空白并按根语言小写，限制规范化后的 Unicode 码点
     */
    public static String keyword(String value, boolean allowEmpty) {
        String normalized = value == null ? "" : WHITESPACE.matcher(value).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
        if ((!allowEmpty && normalized.isEmpty()) || normalized.codePointCount(0, normalized.length()) > 64) {
            throw new BusinessException(SearchErrorCode.INVALID_REQUEST);
        }
        return normalized;
    }

    /**
     * 转义 LIKE 元字符，叹号作为固定转义符
     */
    public static String like(String keyword) {
        return "%" + keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    /**
     * 校验正数雪花 ID
     */
    public static void id(String value) {
        try {
            if (value == null || !value.matches("[1-9][0-9]{0,18}") || Long.parseLong(value) <= 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            throw new BusinessException(SearchErrorCode.INVALID_REQUEST);
        }
    }
}
