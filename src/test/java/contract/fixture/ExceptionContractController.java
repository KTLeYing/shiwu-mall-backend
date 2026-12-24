package contract.fixture;

import java.io.IOException;
import java.util.Map;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.test.exception.TestErrorCode;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 提供仅在测试环境注册的异常与日志验证接口
 */
@RestController
@RequestMapping("/__contract")
public class ExceptionContractController {

    private final Validator validator;

    /**
     * 注入字段校验器
     */
    public ExceptionContractController(Validator validator) {
        this.validator = validator;
    }

    /**
     * 回显数据，验证日志脱敏不会修改真实响应
     */
    @PostMapping("/logging")
    public Map<String, Object> echo(@RequestBody Map<String, Object> body) {
        return body;
    }

    /**
     * 返回二进制数据，验证下载内容不受日志影响
     */
    @GetMapping(value = "/binary", produces = "application/octet-stream")
    public byte[] binary() {
        return new byte[] {0, 1, 2, 3, 4};
    }

    /**
     * 模拟直接触发的字段校验异常
     */
    @GetMapping("/constraint-violation")
    public void constraintViolation() {
        throw new ConstraintViolationException(validator.validate(new Input("")));
    }

    /**
     * 模拟服务端返回值不符合校验约定
     */
    @GetMapping("/invalid-return")
    @NotNull
    public String invalidReturnValue() {
        return null;
    }

    /**
     * 模拟框架拒绝访问的异常
     */
    @GetMapping("/forbidden")
    public void forbidden() {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "private-framework-detail");
    }

    /**
     * 验证方法授权拒绝经过 MVC 后仍保持安全错误边界
     */
    @GetMapping("/method-denied")
    @PreAuthorize("denyAll()")
    public void methodDenied() {
        throw new IllegalStateException("方法授权失败时不应执行方法体");
    }

    /**
     * 模拟模块状态冲突异常
     */
    @GetMapping("/business-conflict")
    public void businessConflict() {
        throw new BusinessException(TestErrorCode.STATE_CONFLICT);
    }

    /**
     * 模拟模块资源不存在的异常
     */
    @GetMapping("/business-not-found")
    public void businessNotFound() {
        throw new BusinessException(TestErrorCode.RESOURCE_NOT_FOUND);
    }

    /**
     * 描述测试接口使用的字段校验请求
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Input {

        @NotBlank(message = "名称不能为空")
        @Size(max = 20, message = "名称不能超过20个字符")
        private String name;
    }

    /**
     * 验证请求体参数
     */
    @PostMapping("/validation")
    public Input validate(@Valid @RequestBody Input input) {
        return input;
    }

    /**
     * 验证查询参数的类型和范围
     */
    @GetMapping("/quantity")
    public int quantity(@RequestParam @Min(value = 1, message = "数量必须大于0") int quantity) {
        return quantity;
    }

    /**
     * 模拟未知系统异常
     */
    @GetMapping("/unexpected")
    public void unexpected() {
        throw new IllegalStateException("private-database-password-must-not-leak");
    }

    /**
     * 模拟容器级错误转发
     */
    @GetMapping("/servlet-error")
    public void servletError(HttpServletResponse response) throws IOException {
        response.sendError(404, "private-servlet-detail");
    }

    /**
     * 模拟容器级服务端错误转发
     */
    @GetMapping("/servlet-server-error")
    public void servletServerError(HttpServletResponse response) throws IOException {
        response.sendError(500, "private-servlet-server-detail");
    }
}
