package se.oscarwiklund.twlan2.backend.web;

import se.oscarwiklund.twlan2.backend.service.AuthService;
import se.oscarwiklund.twlan2.backend.service.VictoryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthService authService;
    private final VictoryService victoryService;
    private final se.oscarwiklund.twlan2.backend.service.AdminLogService adminLog;

    public WebConfig(AuthService authService, VictoryService victoryService, se.oscarwiklund.twlan2.backend.service.AdminLogService adminLog) {
        this.adminLog = adminLog;
        this.authService = authService;
        this.victoryService = victoryService;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**").allowedOrigins("http://localhost:5173").allowedHeaders("*").allowedMethods("*");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
                // Spring skips afterCompletion when preHandle returns false (401/403/423 below), so whatever an earlier
                // request on this pooled thread left behind is cleared here: else a request without a valid token
                // would run as the account of the last refused one
                WorldContext.clear();
                VillageContext.clear();
                AccountContext.clear();
                if ("OPTIONS".equals(request.getMethod())) {
                    return true;
                }
                String world = request.getHeader("X-World-Id");
                if (world != null && !world.isBlank()) {
                    try {
                        WorldContext.set(Long.parseLong(world.trim()));
                    } catch (NumberFormatException e) {
                        WorldContext.clear();
                    }
                }
                String village = request.getHeader("X-Village-Id");
                if (village != null && !village.isBlank()) {
                    try {
                        VillageContext.set(Long.parseLong(village.trim()));
                    } catch (NumberFormatException ignored) {
                        // no such village: the first one is used
                    }
                }
                String auth = request.getHeader("Authorization");
                if (auth != null && auth.startsWith("Bearer ")) {
                    authService.resolve(auth.substring(7).trim()).ifPresent(AccountContext::set);
                }
                if (AccountContext.get() == null && !isPublic(request)) {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\":\"Please log in.\"}");
                    return false;
                }
                if (request.getRequestURI().startsWith("/api/admin") && !AccountContext.get().isAdmin()) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\":\"Admins only.\"}");
                    return false;
                }
                if (isClosedWorldMutation(request)) {
                    response.setStatus(423); // Locked
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\":\"This world has ended.\"}");
                    return false;
                }
                return true;
            }

            @Override
            public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
                var who = AccountContext.get();
                if (who != null && who.isAdmin() && !"GET".equals(request.getMethod()) && request.getRequestURI().startsWith("/api/admin")) {
                    adminLog.record(who.getUsername(), request.getMethod(), request.getRequestURI(), response.getStatus());
                }
                WorldContext.clear();
                VillageContext.clear();
                AccountContext.clear();
            }
        }).addPathPatterns("/api/**");
    }

    // A world that met its victory condition is read-only: reports/map/stats stay browsable (GET), but no
    // further game action is accepted, for anyone (including its own admin routes are exempt so an admin can
    // still manage it). Auth/account endpoints are exempt too - logging out of a closed world must still work.
    private boolean isClosedWorldMutation(HttpServletRequest request) {
        if ("GET".equals(request.getMethod())) return false;
        String path = request.getRequestURI();
        if (path.startsWith("/api/admin") || path.startsWith("/api/auth") || path.startsWith("/api/account") || path.startsWith("/api/friends")) return false;
        Long worldId = WorldContext.get();
        return worldId != null && victoryService.isClosed(worldId);
    }

    // Register, login and the world list: the start page shows these before anyone is logged in.
    private static boolean isPublic(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        return (path.equals("/api/auth/register") || path.equals("/api/auth/login")) && "POST".equals(method)
                || path.equals("/api/worlds") && "GET".equals(method)
                || path.equals("/api/client-error") && "POST".equals(method);
    }
}
