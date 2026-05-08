package com.example.autodd.common;

import lombok.Getter;

@Getter
public enum ResultCode {

    SUCCESS(200, "success"),
    BAD_REQUEST(400, "Bad Request"),
    PARAM_ERROR(400001, "Parameter validation failed"),
    BUSINESS_ERROR(400002, "Business logic error"),
    INTERNAL_SERVER_ERROR(500, "Internal Server Error"),
    SYSTEM_ERROR(500001, "System error");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
