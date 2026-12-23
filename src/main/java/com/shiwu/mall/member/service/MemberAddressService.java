package com.shiwu.mall.member.service;

import java.util.List;
import java.util.Objects;
import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.common.util.IdGenerator;
import com.shiwu.mall.member.dto.request.MemberAddressSaveRequest;
import com.shiwu.mall.member.dto.request.MemberAddressVersionRequest;
import com.shiwu.mall.member.dto.vo.AddressVO;
import com.shiwu.mall.member.exception.MemberAddressErrorCode;
import com.shiwu.mall.member.mapper.MemberAddressMapper;
import com.shiwu.mall.member.mapper.MemberResourceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 在会员行锁内维护收货地址数量默认状态和编辑版本
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemberAddressService {

    private final MemberAddressMapper memberAddressMapper;
    private final MemberResourceMapper memberResourceMapper;

    /**
     * 返回当前会员地址默认地址优先
     */
    public List<AddressVO> list(String memberId) {
        return memberAddressMapper.list(memberId);
    }

    /**
     * 返回当前会员拥有的地址供结算复用
     */
    public AddressVO owned(String memberId, String id) {
        AddressVO addressVO = memberAddressMapper.owned(memberId, id);
        if (addressVO == null) {
            throw new BusinessException(MemberAddressErrorCode.ADDRESS_NOT_FOUND);
        }
        return addressVO;
    }

    /**
     * 新增或按版本修改收货地址首个地址自动设为默认
     */
    @Transactional
    public String save(String memberId, MemberAddressSaveRequest input) {
        lock(memberId);
        normalize(input);
        List<AddressVO> addresses = list(memberId);
        String id = input.getId();
        if (!StringUtils.hasText(id)) {
            if (addresses.size() >= 20) {
                throw new BusinessException(MemberAddressErrorCode.ADDRESS_LIMIT);
            }
            id = Long.toString(IdGenerator.nextId());
            input.setIsDefault(addresses.isEmpty() || Boolean.TRUE.equals(input.getIsDefault()));
            if (Boolean.TRUE.equals(input.getIsDefault())) {
                memberAddressMapper.clearDefault(memberId, id);
            }
            memberAddressMapper.insert(memberId, id, input);
        } else {
            AddressVO current = owned(memberId, id);
            version(current, input.getVersion());
            // 默认地址通过显式设置其他地址切换保证始终存在默认地址
            input.setIsDefault(Boolean.TRUE.equals(current.getIsDefault()) || Boolean.TRUE.equals(input.getIsDefault()));
            if (Boolean.TRUE.equals(input.getIsDefault())) {
                memberAddressMapper.clearDefault(memberId, id);
            }
            changed(memberAddressMapper.update(memberId, input));
        }
        log.info("[收货地址处理]保存地址完成, memberId={}, addressId={}", memberId, id);
        return id;
    }

    /**
     * 按版本设置默认地址并清除其他默认标记
     */
    @Transactional
    public void makeDefault(String memberId, MemberAddressVersionRequest input) {
        lock(memberId);
        AddressVO addressVO = owned(memberId, input.getId());
        version(addressVO, input.getVersion());
        memberAddressMapper.clearDefault(memberId, input.getId());
        changed(memberAddressMapper.makeDefault(memberId, input.getId(), input.getVersion()));
        log.info("[收货地址处理]设置默认地址完成, memberId={}, addressId={}", memberId, input.getId());
    }

    /**
     * 删除指定版本地址并稳定提升最早剩余地址为默认
     */
    @Transactional
    public void delete(String memberId, MemberAddressVersionRequest input) {
        lock(memberId);
        AddressVO current = owned(memberId, input.getId());
        version(current, input.getVersion());
        changed(memberAddressMapper.delete(memberId, input.getId(), input.getVersion()));
        if (Boolean.TRUE.equals(current.getIsDefault())) {
            List<AddressVO> remaining = list(memberId);
            if (!remaining.isEmpty()) {
                AddressVO next = remaining.get(0);
                changed(memberAddressMapper.makeDefault(memberId, next.getId(), next.getVersion()));
            }
        }
        log.info("[收货地址处理]删除地址完成, memberId={}, addressId={}", memberId, input.getId());
    }

    private void lock(String memberId) {
        if (memberResourceMapper.lockMember(memberId) == null) {
            throw new BusinessException(MemberAddressErrorCode.MEMBER_NOT_FOUND);
        }
    }

    private void version(AddressVO addressVO, Integer version) {
        if (version == null || !Objects.equals(addressVO.getVersion(), version)) {
            throw new BusinessException(MemberAddressErrorCode.VERSION_CONFLICT);
        }
    }

    private void changed(int count) {
        if (count != 1) {
            throw new BusinessException(MemberAddressErrorCode.VERSION_CONFLICT);
        }
    }

    private void normalize(MemberAddressSaveRequest input) {
        input.setRecipient(trim(input.getRecipient()));
        input.setPhone(trim(input.getPhone()));
        input.setProvince(trim(input.getProvince()));
        input.setCity(trim(input.getCity()));
        input.setDistrict(trim(input.getDistrict()));
        input.setDetailAddress(trim(input.getDetailAddress()));
        if (!text(input.getRecipient(), 32) || !input.getPhone().matches("[0-9]{11}")
                || !text(input.getProvince(), 64) || !text(input.getCity(), 64) || !text(input.getDistrict(), 64)
                || !text(input.getDetailAddress(), 256) || input.getIsDefault() == null) {
            throw new BusinessException(MemberAddressErrorCode.ADDRESS_INVALID);
        }
    }

    private String trim(String text) {
        return text == null ? "" : text.trim();
    }

    private boolean text(String text, int max) {
        return StringUtils.hasText(text) && text.length() <= max;
    }
}
