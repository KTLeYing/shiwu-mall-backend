package com.shiwu.mall.member.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 会员性别字典
 */
@Getter
@RequiredArgsConstructor
public enum MemberGenderEnum {

    MALE("MALE", "男"),
    FEMALE("FEMALE", "女"),
    UNDISCLOSED("UNDISCLOSED", "保密");

    private final String code;
    private final String desc;
}
