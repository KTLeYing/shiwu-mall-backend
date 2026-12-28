package com.shiwu.mall.member.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.shiwu.mall.admin.dto.vo.EnumOptionVO;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.member.dto.request.MemberContactSaveRequest;
import com.shiwu.mall.member.dto.vo.MemberContactVO;
import com.shiwu.mall.member.entity.MemberUser;
import com.shiwu.mall.member.enums.MemberGenderEnum;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.mapper.MemberContactMapper;
import com.shiwu.mall.member.mapper.MemberSecurityMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 维护本人联系资料，版本与昵称头像互相独立
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MemberContactService {

    private final MemberContactMapper memberContactMapper;

    private final MemberSecurityMapper memberSecurityMapper;

    /**
     * 读取本人最新联系资料
     */
    public MemberContactVO current(String memberId) {
        MemberUser member = memberContactMapper.current(memberId);
        if (member == null) {
            throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        MemberContactVO contact = new MemberContactVO();
        contact.setEmail(member.getEmail() == null ? "" : member.getEmail());
        contact.setPhone(member.getPhone() == null ? "" : member.getPhone());
        contact.setGender(member.getGender() == null ? "" : member.getGender());
        contact.setBirthday(member.getBirthday() == null ? "" : member.getBirthday().toString());
        contact.setEmailNotificationEnabled(!Boolean.FALSE.equals(member.getEmailNotificationEnabled()));
        contact.setContactVersion(member.getContactVersion() == null ? 0 : member.getContactVersion());
        return contact;
    }

    /**
     * 锁定会员行并校验独立版本后保存
     */
    @Transactional
    public MemberContactVO save(String memberId, MemberContactSaveRequest input) {
        if (input == null || input.getContactVersion() == null || input.getContactVersion() < 0
                || !valid(input.getEmail(), input.getPhone(), input.getGender(), input.getBirthday())) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
        MemberUser member = memberContactMapper.lock(memberId);
        if (member == null) {
            throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        int version = member.getContactVersion() == null ? 0 : member.getContactVersion();
        if (version == Integer.MAX_VALUE || version != input.getContactVersion()) {
            throw new BusinessException(MemberErrorCode.CONTACT_VERSION_CONFLICT);
        }
        input.setEmail(input.getEmail().trim().toLowerCase(Locale.ROOT));
        input.setPhone(input.getPhone().trim());
        input.setEmailNotificationEnabled(!Boolean.FALSE.equals(input.getEmailNotificationEnabled()));
        if (!Objects.equals(member.getEmail(), input.getEmail())) {
            memberSecurityMapper.revoke(memberId);
        }
        if (memberContactMapper.save(memberId, input) != 1) {
            throw new BusinessException(MemberErrorCode.CONTACT_VERSION_CONFLICT);
        }
        log.info("[会员联系资料处理]资料保存完成, memberId={}, contactVersion={}", memberId, version + 1);
        return current(memberId);
    }

    /**
     * 校验注册和联系方式共同业务边界
     */
    public static boolean valid(String email, String phone, String gender, LocalDate birthday) {
        return email != null && email.trim().length() <= 256 && email.trim().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
                && phone != null && phone.trim().matches("1[3-9][0-9]{9}")
                && Arrays.stream(MemberGenderEnum.values()).anyMatch(value -> value.getCode().equals(gender))
                && birthday != null && !birthday.isBefore(LocalDate.of(1900, 1, 1))
                && !birthday.isAfter(LocalDate.now(ZoneId.of("Asia/Shanghai")));
    }

    /**
     * 返回统一性别选项
     */
    public List<EnumOptionVO> options() {
        return Arrays.stream(MemberGenderEnum.values()).map(value -> {
            EnumOptionVO option = new EnumOptionVO(value.getCode(), value.getDesc());
            return option;
        }).toList();
    }
}
