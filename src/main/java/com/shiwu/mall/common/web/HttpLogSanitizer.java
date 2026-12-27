package com.shiwu.mall.common.web;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 对统一接口日志中的参数和 JSON 正文脱敏
 */
@Component
@RequiredArgsConstructor
public class HttpLogSanitizer {

    private static final List<String> SENSITIVE_KEYS = List.of(
            "password", "passwd", "pwd", "token", "secret", "authorization", "cookie", "credential",
            "birthday", "gender", "birthdate", "生日", "性别", "session", "phone", "mobile", "email", "address", "recipient", "province", "city", "district", "remark", "idcard", "cardnumber",
            "密码", "令牌", "密钥", "手机号", "身份证");

    private final JsonMapper jsonMapper;

    /**
     * 只记录完整且能够安全解析的 JSON 正文
     */
    public String sanitizeBody(byte[] body, String contentType, boolean overflow) {
        if (overflow) {
            return "[正文超过日志上限，已省略]";
        }
        if (body.length == 0) {
            return "[空正文]";
        }
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("json")) {
            return "[非JSON正文已省略]";
        }
        try {
            Object value = jsonMapper.readValue(new String(body, StandardCharsets.UTF_8), Object.class);
            if (!(value instanceof Map<?, ?>) && !(value instanceof List<?>)) {
                return "[非结构化JSON正文已省略]";
            }
            return singleLine(jsonMapper.writeValueAsString(redact(value)));
        } catch (Exception exception) {
            return "[非标准JSON正文已省略]";
        }
    }

    /**
     * 解码查询参数后按参数名脱敏，不记录认证头或 Cookie
     */
    public String sanitizeQuery(String query, int limit) {
        if (query == null || query.isBlank()) {
            return "[无查询参数]";
        }
        if (query.length() > limit) {
            return "[查询参数超过日志上限，已省略]";
        }
        try {
            List<String> parameters = new ArrayList<>();
            for (String parameter : query.split("&")) {
                String[] pair = parameter.split("=", 2);
                String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
                String value = pair.length == 2 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
                parameters.add(singleLine(key) + "=" + (isSensitive(key) ? "[已脱敏]" : singleLine(value)));
            }
            return String.join("&", parameters);
        } catch (IllegalArgumentException exception) {
            return "[查询参数格式错误，已省略]";
        }
    }

    /**
     * 将控制字符转换为可见文本，防止日志被换行拆分
     */
    public String singleLine(String value) {
        return value.replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t");
    }

    /**
     * 递归处理 JSON 对象和数组中的敏感字段
     */
    private Object redact(Object value) {
        if (value instanceof Map<?, ?> source) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : source.entrySet()) {
                String key = String.valueOf(entry.getKey());
                result.put(key, isSensitive(key) ? "[已脱敏]" : redact(entry.getValue()));
            }
            return result;
        }
        if (value instanceof List<?> source) {
            return source.stream().map(this::redact).toList();
        }
        return value;
    }

    /**
     * 识别常见敏感字段，兼容大小写和下划线命名
     */
    private boolean isSensitive(String key) {
        String normalized = key.toLowerCase(Locale.ROOT).replaceAll("[_\\-\\s]", "");
        return SENSITIVE_KEYS.stream().anyMatch(normalized::contains);
    }
}
