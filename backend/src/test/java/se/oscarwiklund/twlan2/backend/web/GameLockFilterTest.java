package se.oscarwiklund.twlan2.backend.web;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import se.oscarwiklund.twlan2.backend.service.GameLock;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The handler runs under the GameLock, but the bytes reach the client only after it is released:
// a client that stops reading must not stall the tick, the NPCs and every other request.
class GameLockFilterTest {

    private final GameLock lock = new GameLock();
    private final GameLockFilter filter = new GameLockFilter(lock);

    // Records whether the lock was held when bytes were written to the "socket".
    private class SocketResponse extends MockHttpServletResponse {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        boolean writtenUnderLock;

        @Override
        public ServletOutputStream getOutputStream() {
            return new ServletOutputStream() {
                @Override public void write(int b) { note(); bytes.write(b); }
                @Override public void write(byte[] b, int off, int len) { note(); bytes.write(b, off, len); }
                @Override public boolean isReady() { return true; }
                @Override public void setWriteListener(WriteListener l) { }
            };
        }

        private void note() {
            if (lock.isHeldByCurrentThread()) writtenUnderLock = true;
        }
    }

    @Test
    void handlerRunsUnderTheLockButTheBodyIsSentAfterIt() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/villages");
        SocketResponse res = new SocketResponse();
        boolean[] handlerLocked = {false};

        filter.doFilter(req, res, (rq, rs) -> {
            handlerLocked[0] = lock.isHeldByCurrentThread();
            rs.getOutputStream().write("{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
        });

        assertTrue(handlerLocked[0]);
        assertFalse(res.writtenUnderLock);
        assertEquals("{\"ok\":true}", res.bytes.toString(StandardCharsets.UTF_8));
    }

    @Test
    void theLiveStreamIsNotBuffered() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", GameLockFilter.EVENTS);
        SocketResponse res = new SocketResponse();

        filter.doFilter(req, res, (rq, rs) -> rs.getOutputStream().write("data: {}\n\n".getBytes(StandardCharsets.UTF_8)));

        assertTrue(res.writtenUnderLock); // went straight through, not held back in a buffer
        assertEquals("data: {}\n\n", res.bytes.toString(StandardCharsets.UTF_8));
    }
}
