package com.shiwu.mall.common.web;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;

/**
 * 直接转发响应，仅保留有大小限制的日志副本，不缓存完整下载内容
 */
class BoundedResponseWrapper extends HttpServletResponseWrapper {

    private final int limit;

    private final ByteArrayOutputStream captured = new ByteArrayOutputStream();

    private ServletOutputStream stream;

    private PrintWriter writer;

    private boolean outputStreamRequested;

    private boolean errorSent;

    private long bodySize;

    /**
     * 设置日志正文的最大缓存字节数
     */
    BoundedResponseWrapper(HttpServletResponse response, int limit) {
        super(response);
        this.limit = limit;
    }

    /**
     * 返回同时执行真实输出和限量复制的字节流
     */
    @Override
    public ServletOutputStream getOutputStream() throws IOException {
        if (writer != null) {
            throw new IllegalStateException("已经获取字符输出流");
        }
        outputStreamRequested = true;
        return capturedStream();
    }

    /**
     * 保留原响应的字符编码和字符流使用约束
     */
    @Override
    public PrintWriter getWriter() throws IOException {
        if (outputStreamRequested) {
            throw new IllegalStateException("已经获取字节输出流");
        }
        if (writer == null) {
            writer = new PrintWriter(new OutputStreamWriter(capturedStream(), getCharacterEncoding()));
        }
        return writer;
    }

    /**
     * 清空被重置响应的日志副本
     */
    @Override
    public void resetBuffer() {
        super.resetBuffer();
        captured.reset();
        bodySize = 0;
    }

    /**
     * 同步重置响应元信息和日志副本
     */
    @Override
    public void reset() {
        super.reset();
        captured.reset();
        bodySize = 0;
        errorSent = false;
    }

    /**
     * 将错误正文日志交给后续错误转发记录
     */
    @Override
    public void sendError(int status) throws IOException {
        errorSent = true;
        super.sendError(status);
    }

    /**
     * 将携带描述的错误转发交给统一错误控制器处理
     */
    @Override
    public void sendError(int status, String message) throws IOException {
        errorSent = true;
        super.sendError(status, message);
    }

    /**
     * 刷新字符缓冲区，保证日志副本与真实输出一致
     */
    void flushWriter() {
        if (writer != null) {
            writer.flush();
        }
    }

    /**
     * 返回有限长度的正文副本
     */
    byte[] getCapturedBody() {
        return captured.toByteArray();
    }

    /**
     * 判断真实正文是否超过日志限制
     */
    boolean isOverflow() {
        return bodySize > limit;
    }

    /**
     * 判断是否已经提交 Servlet 错误转发
     */
    boolean isErrorSent() {
        return errorSent;
    }

    /**
     * 创建不改变实际输出行为的日志复制流
     */
    private ServletOutputStream capturedStream() throws IOException {
        if (stream == null) {
            ServletOutputStream delegate = super.getOutputStream();
            stream = new ServletOutputStream() {

                /**
                 * 转发非阻塞输出就绪状态
                 */
                @Override
                public boolean isReady() {
                    return delegate.isReady();
                }

                /**
                 * 转发非阻塞输出监听器
                 */
                @Override
                public void setWriteListener(WriteListener listener) {
                    delegate.setWriteListener(listener);
                }

                /**
                 * 输出单个字节并限量保留副本
                 */
                @Override
                public void write(int value) throws IOException {
                    delegate.write(value);
                    bodySize++;
                    if (captured.size() < limit) {
                        captured.write(value);
                    }
                }

                /**
                 * 直接转发全部数据，仅复制日志允许的部分
                 */
                @Override
                public void write(byte[] bytes, int offset, int length) throws IOException {
                    delegate.write(bytes, offset, length);
                    bodySize += length;
                    int remaining = limit - captured.size();
                    if (remaining > 0) {
                        captured.write(bytes, offset, Math.min(remaining, length));
                    }
                }

                /**
                 * 刷新真实输出流
                 */
                @Override
                public void flush() throws IOException {
                    delegate.flush();
                }

                /**
                 * 关闭真实输出流
                 */
                @Override
                public void close() throws IOException {
                    delegate.close();
                }
            };
        }
        return stream;
    }
}
