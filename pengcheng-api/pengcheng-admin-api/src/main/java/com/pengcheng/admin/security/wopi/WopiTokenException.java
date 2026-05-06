package com.pengcheng.admin.security.wopi;

/**
 * WOPI token 校验失败异常。
 */
public class WopiTokenException extends RuntimeException {

    private final String code;

    public WopiTokenException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
