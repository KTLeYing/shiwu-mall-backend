package com.shiwu.mall.member.service;

import java.security.SecureRandom;
import java.util.HexFormat;

import org.springframework.stereotype.Component;

/**
 * 使用安全随机数生成与数据库主键无关的展示编号
 */
@Component
public class MemberNumberGenerator {

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 返回 SW 加十六位大写十六进制编号
     */
    public String nextNumber() {
        byte[] bytes = new byte[8];
        secureRandom.nextBytes(bytes);
        return "SW" + HexFormat.of().withUpperCase().formatHex(bytes);
    }
}
