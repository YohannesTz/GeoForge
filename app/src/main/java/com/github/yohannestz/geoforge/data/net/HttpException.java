package com.github.yohannestz.geoforge.data.net;

import java.io.IOException;

public final class HttpException extends IOException {
    public final int code;

    public HttpException(int code, String message) {
        super(message);
        this.code = code;
    }
}
