package com.pengcheng.file.security;

/**
 * 文件安全校验失败异常。
 * <p>
 * 携带稳定错误码（{@link #getCode()}）和中文 message，便于前端做提示与埋点。
 */
public class FileSecurityException extends RuntimeException {

    private final String code;

    public FileSecurityException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
