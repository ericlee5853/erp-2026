package com.example.ERPsystem;

import java.util.*;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import static com.example.ERPsystem.Data.*;

@Configuration
class SessionWeb implements WebMvcConfigurer, HandlerInterceptor {
    final Access access;

    SessionWeb(Access access) {
        this.access = access;
    }

    public void addInterceptors(InterceptorRegistry r) {
        r.addInterceptor(this).excludePathPatterns("/css/**", "/js/**", "/error", "/favicon.ico");
    }

    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("X-Frame-Options", "DENY");
        String path = req.getServletPath();
        if (path.isEmpty())
            path = req.getRequestURI();
        var session = req.getSession();
        String token = (String) session.getAttribute("_csrf");
        if (token == null) {
            token = UUID.randomUUID().toString();
            session.setAttribute("_csrf", token);
        }
        req.setAttribute("_csrf", Map.of("token", token, "headerName", "X-CSRF-TOKEN"));
        Long n = (Long) session.getAttribute("loginUser");
        Access.User user = null;
        if (n != null)
            try {
                user = access.active(n);
            } catch (Problem ex) {
                session.removeAttribute("loginUser");
            }
        if (!Set.of("/login", "/api/login").contains(path) && user == null) {
            if (path.startsWith("/api/"))
                throw new Problem(401, "로그인이 필요합니다.");
            res.sendRedirect("/login");
            return false;
        }
        if (!Set.of("GET", "HEAD").contains(req.getMethod()))
            allow(token.equals(req.getHeader("X-CSRF-TOKEN"))
                    || (!path.startsWith("/api/") && token.equals(req.getParameter("_csrf"))));
        req.setAttribute("user", user);
        return true;
    }
}

@RestControllerAdvice
class Errors {
    @ExceptionHandler(Problem.class)
    ResponseEntity<?> problem(Problem e) {
        return ResponseEntity.status(e.status).body(Map.of("message", e.getMessage(), "error",
                Map.of("message", e.getMessage(), "fields", Map.of(), "code", switch (e.status) {
                case 400 -> "INVALID_INPUT";
                case 401 -> "UNAUTHORIZED";
                case 403 -> "FORBIDDEN";
                case 404 -> "NOT_FOUND";
                default -> "CONFLICT";
                })));
    }

    @ExceptionHandler({ IllegalArgumentException.class, java.time.DateTimeException.class,
            ArithmeticException.class, org.springframework.http.converter.HttpMessageNotReadableException.class })
    ResponseEntity<?> invalid() {
        return problem(new Problem(400, "입력 형식이 올바르지 않습니다."));
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    ResponseEntity<?> conflict() {
        return problem(new Problem(409, "중복 또는 연결된 자료와 입력 범위를 확인하세요."));
    }
}
