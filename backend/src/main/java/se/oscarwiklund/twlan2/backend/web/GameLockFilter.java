package se.oscarwiklund.twlan2.backend.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;
import se.oscarwiklund.twlan2.backend.service.GameLock;

import java.io.IOException;

// Every API request runs under the GameLock, GETs too: the village screens settle and save resources (toDto). Wraps
// the whole handler, so the village is loaded after the lock is taken and saved before it is released. The response
// is buffered and only sent after the lock is released, so a client that stops reading can't stall the game. The
// live-update stream (SSE) is not buffered: it returns its emitter at once and must stream.
@Component
public class GameLockFilter extends OncePerRequestFilter {

    private final GameLock gameLock;

    public GameLockFilter(GameLock gameLock) {
        this.gameLock = gameLock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean stream = EVENTS.equals(request.getRequestURI());
        ContentCachingResponseWrapper buffered = stream ? null : new ContentCachingResponseWrapper(response);
        HttpServletResponse target = stream ? response : buffered;
        try {
            gameLock.run(() -> {
                try {
                    chain.doFilter(request, target);
                } catch (IOException | ServletException e) {
                    throw new Wrapped(e);
                }
            });
        } catch (Wrapped w) {
            if (w.getCause() instanceof IOException io) throw io;
            throw (ServletException) w.getCause();
        }
        if (buffered != null) buffered.copyBodyToResponse(); // outside the lock: the socket write may block
    }

    static final String EVENTS = "/api/events";

    private static class Wrapped extends RuntimeException {
        Wrapped(Exception cause) { super(cause); }
    }
}
