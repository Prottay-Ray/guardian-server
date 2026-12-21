package io.github.prottayray.guardian.server.security;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.ByteArrayInputStream;
import lombok.RequiredArgsConstructor;

// Lets the controller read a body that signature verification has already consumed.
public class CachedBodyRequest extends HttpServletRequestWrapper {

    private final ByteArrayInputStream body;

    public CachedBodyRequest(HttpServletRequest request, byte[] body) {
        super(request);
        this.body = new ByteArrayInputStream(body);
    }

    @Override
    public ServletInputStream getInputStream() {
        return new CachedInputStream(body);
    }

    @RequiredArgsConstructor
    private static final class CachedInputStream extends ServletInputStream {

        private final ByteArrayInputStream source;

        @Override
        public int read() {
            return source.read();
        }

        @Override
        public boolean isFinished() {
            return source.available() == 0;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setReadListener(ReadListener listener) {
            throw new UnsupportedOperationException("Asynchronous reads are not supported");
        }
    }
}
