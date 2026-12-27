package com.shiwu.mall.member.service;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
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
import com.shiwu.mall.member.dto.request.MemberProfileSaveRequest;
import com.shiwu.mall.member.dto.vo.MemberMeVO;
import com.shiwu.mall.member.entity.MemberAvatar;
import com.shiwu.mall.member.entity.MemberUser;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.mapper.MemberProfileMapper;
import com.shiwu.mall.member.mapper.MemberUserMapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 维护本人资料和共享数据库头像，父行锁保障多设备编辑隔离
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MemberProfileService {

    private static final long MAX_BYTES = 2L * 1024 * 1024;

    private final MemberProfileMapper memberProfileMapper;

    private final MemberUserMapper memberUserMapper;

    private final MemberNumberGenerator memberNumberGenerator;

    private final MemberContactService memberContactService;

    /**
     * 读取最新资料并为历史空编号会员安全补号
     */
    @Transactional
    public MemberMeVO getCurrent(String memberId) {
        return toVO(lockAndNumber(memberId));
    }

    /**
     * 校验版本后在同一事务更新昵称、头像及联系资料，不改变认证版本
     */
    @Transactional
    public MemberMeVO save(String memberId, MemberProfileSaveRequest input) {
        MemberUser memberUser = lockAndNumber(memberId);
        int currentVersion = version(memberUser);
        if (input == null || input.getProfileVersion() == null || input.getProfileVersion() < 0
                || input.getNickname() == null || input.getNickname().trim().isEmpty()
                || input.getNickname().trim().length() > 64
                || (input.getFile() != null && Boolean.TRUE.equals(input.getRemoveAvatar()))) {
            throw new BusinessException(MemberErrorCode.INVALID_REQUEST);
        }
        if (currentVersion != input.getProfileVersion() || currentVersion == Integer.MAX_VALUE) {
            throw new BusinessException(MemberErrorCode.PROFILE_VERSION_CONFLICT);
        }
        MemberAvatar memberAvatar = input.getFile() == null ? null : sanitize(input.getFile());
        if (memberProfileMapper.save(memberId, input.getNickname().trim(), currentVersion) != 1) {
            throw new BusinessException(MemberErrorCode.PROFILE_VERSION_CONFLICT);
        }
        if (Boolean.TRUE.equals(input.getRemoveAvatar())) {
            memberProfileMapper.deleteAvatar(memberId);
        } else if (memberAvatar != null) {
            if (memberProfileMapper.avatarCount(memberId) == 0) {
                memberProfileMapper.insertAvatar(IdGenerator.nextId(), memberId, memberAvatar);
            } else {
                memberProfileMapper.updateAvatar(memberId, memberAvatar);
            }
        }
        if (input.getContact() != null) {
            memberContactService.save(memberId, input.getContact());
        }
        memberUser.setNickname(input.getNickname().trim());
        memberUser.setProfileVersion(currentVersion + 1);
        log.info("[会员资料处理]资料保存完成, memberId={}, profileVersion={}", memberId, currentVersion + 1);
        return toVO(memberUser);
    }

    /**
     * 只读取当前会话会员的当前头像，查询参数不决定归属
     */
    public MemberAvatar avatar(String memberId) {
        MemberAvatar memberAvatar = memberProfileMapper.avatar(memberId);
        if (memberAvatar == null) {
            throw new BusinessException(MemberErrorCode.AVATAR_NOT_FOUND);
        }
        return memberAvatar;
    }

    private MemberUser lockAndNumber(String memberId) {
        MemberUser memberUser = memberProfileMapper.lock(memberId);
        if (memberUser == null) {
            throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        if (memberUser.getMemberNo() == null || memberUser.getMemberNo().isBlank()) {
            for (int attempt = 0; attempt < 5; attempt++) {
                String number = memberNumberGenerator.nextNumber();
                try {
                    if (memberProfileMapper.assignNumber(memberId, number) == 1) {
                        memberUser.setMemberNo(number);
                        return memberUser;
                    }
                    throw new BusinessException(MemberErrorCode.MEMBER_NO_CONFLICT);
                } catch (DuplicateKeyException exception) {
                    if (memberUserMapper.selectCount(new QueryWrapper<MemberUser>().eq("member_no", number)) == 0) {
                        throw exception;
                    }
                }
            }
            throw new BusinessException(MemberErrorCode.MEMBER_NO_CONFLICT);
        }
        return memberUser;
    }

    private MemberMeVO toVO(MemberUser memberUser) {
        MemberMeVO memberMeVO = new MemberMeVO();
        memberMeVO.setId(memberUser.getId().toString());
        memberMeVO.setUsername(memberUser.getUsername());
        memberMeVO.setNickname(memberUser.getNickname());
        memberMeVO.setMemberNo(memberUser.getMemberNo());
        memberMeVO.setProfileVersion(version(memberUser));
        memberMeVO.setAvatarUrl(memberProfileMapper.avatarCount(memberMeVO.getId()) == 0 ? ""
                : "/api/h5/member/profile/avatar?v=" + memberMeVO.getProfileVersion());
        return memberMeVO;
    }

    private int version(MemberUser memberUser) {
        return memberUser.getProfileVersion() == null ? 0 : memberUser.getProfileVersion();
    }

    private MemberAvatar sanitize(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new BusinessException(MemberErrorCode.AVATAR_INVALID);
        }
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(file.getBytes()))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new BusinessException(MemberErrorCode.AVATAR_INVALID);
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("jpeg") && !format.equals("png")) {
                    throw new BusinessException(MemberErrorCode.AVATAR_INVALID);
                }
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 12000 || height > 12000 || (long) width * height > 24000000) {
                    throw new BusinessException(MemberErrorCode.AVATAR_INVALID);
                }
                BufferedImage source = reader.read(0);
                double scale = Math.min(1D, 512D / Math.max(width, height));
                BufferedImage sanitized = new BufferedImage(Math.max(1, (int) (width * scale)),
                        Math.max(1, (int) (height * scale)), format.equals("jpeg") ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = sanitized.createGraphics();
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(source, 0, 0, sanitized.getWidth(), sanitized.getHeight(), null);
                } finally {
                    graphics.dispose();
                }
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(sanitized, format, output) || output.size() > MAX_BYTES) {
                    throw new BusinessException(MemberErrorCode.AVATAR_INVALID);
                }
                MemberAvatar memberAvatar = new MemberAvatar();
                memberAvatar.setContentType(format.equals("jpeg") ? "image/jpeg" : "image/png");
                memberAvatar.setContent(output.toByteArray());
                return memberAvatar;
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException exception) {
            log.warn("[会员资料处理]头像解析失败");
            throw new BusinessException(MemberErrorCode.AVATAR_INVALID);
        }
    }
}
