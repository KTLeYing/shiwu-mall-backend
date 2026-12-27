package com.shiwu.mall.member;

import java.time.LocalDate;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.member.dto.request.RegisterRequest;
import com.shiwu.mall.member.entity.MemberUser;
import com.shiwu.mall.member.exception.MemberErrorCode;
import com.shiwu.mall.member.mapper.MemberUserMapper;
import com.shiwu.mall.member.service.MemberAccountService;
import com.shiwu.mall.member.service.MemberNumberGenerator;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证随机编号碰撞有限重试且不吞掉数据库依赖异常
 */
class MemberNumberCollisionTests {

    private final MemberUserMapper memberUserMapper = mock(MemberUserMapper.class);

    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    private final MemberNumberGenerator memberNumberGenerator = mock(MemberNumberGenerator.class);

    private final MemberAccountService memberAccountService = new MemberAccountService(memberUserMapper, passwordEncoder, memberNumberGenerator);

    /**
     * 编号发生碰撞后重新生成并成功，账号其他内容保持一致
     */
    @Test
    void numberCollisionRetriesWithNewNumber() {
        when(memberNumberGenerator.nextNumber()).thenReturn("SW0000000000000001", "SW0000000000000002");
        when(memberUserMapper.insert(any(MemberUser.class))).thenThrow(new DuplicateKeyException("duplicate number")).thenAnswer(invocation -> {
            MemberUser memberUser = invocation.getArgument(0);
            assertThat(memberUser.getMemberNo()).isEqualTo("SW0000000000000002");
            assertThat(memberUser.getProfileVersion()).isZero();
            return 1;
        });
        when(memberUserMapper.selectCount(any())).thenReturn(0L, 1L);
        memberAccountService.register(input());
        verify(memberUserMapper, times(2)).insert(any(MemberUser.class));
    }

    /**
     * 编号持续碰撞最多重试五次并返回明确业务码
     */
    @Test
    void exhaustedNumberCollisionsReturnBusinessCode() {
        when(memberUserMapper.insert(any(MemberUser.class))).thenThrow(new DuplicateKeyException("duplicate number"));
        when(memberUserMapper.selectCount(any())).thenReturn(0L, 1L, 0L, 1L, 0L, 1L, 0L, 1L, 0L, 1L);
        assertBusiness(MemberErrorCode.MEMBER_NO_CONFLICT);
        verify(memberUserMapper, times(5)).insert(any(MemberUser.class));
    }

    /**
     * 用户名冲突仍返回原有业务码而不重试编号
     */
    @Test
    void usernameCollisionKeepsOriginalError() {
        when(memberUserMapper.insert(any(MemberUser.class))).thenThrow(new DuplicateKeyException("duplicate username"));
        when(memberUserMapper.selectCount(any())).thenReturn(1L);
        assertBusiness(MemberErrorCode.USERNAME_EXISTS);
        verify(memberUserMapper).insert(any(MemberUser.class));
    }

    /**
     * 未识别唯一键冲突和连接故障直接传播以免误报普通业务失败
     */
    @Test
    void unrelatedConstraintsAndDependencyFailuresPropagate() {
        DuplicateKeyException unknown = new DuplicateKeyException("other constraint");
        when(memberUserMapper.insert(any(MemberUser.class))).thenThrow(unknown);
        when(memberUserMapper.selectCount(any())).thenReturn(0L);
        assertThatThrownBy(() -> memberAccountService.register(input())).isSameAs(unknown);
        DataAccessResourceFailureException dependency = new DataAccessResourceFailureException("test unavailable");
        when(memberUserMapper.insert(any(MemberUser.class))).thenThrow(dependency);
        assertThatThrownBy(() -> memberAccountService.register(input())).isSameAs(dependency);
    }

    private void assertBusiness(MemberErrorCode code) {
        assertThatThrownBy(() -> memberAccountService.register(input())).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }

    private RegisterRequest input() {
        RegisterRequest input = new RegisterRequest();
        input.setEmail("fixture@example.test");
        input.setPhone("13800138000");
        input.setGender("UNDISCLOSED");
        input.setBirthday(LocalDate.of(2000, 1, 1));
        input.setUsername("collision_member");
        input.setPassword("TestOnlyPassword!23");
        return input;
    }
}
