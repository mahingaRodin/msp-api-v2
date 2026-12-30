package com.msp.configs;

import com.msp.enums.EUserRole;
import com.msp.enums.EUserStatus;
import com.msp.services.UserService;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
@Profile("demo")
@RequiredArgsConstructor
public class DemoAccess implements WebMvcConfigurer, HandlerInterceptor {
    private final UserService users;
    private final JdbcTemplate db;

    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**");
    }

    @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (method.equals("POST") && path.equals("/api/auth/login")) return true;
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken) {
            response.setStatus(401);
            return false;
        }
        var u = users.getCurrentUser();
        if (u.getUserStatus()==EUserStatus.ACTIVE && u.getTenantId()!=null && u.getBranch()!=null
                && u.getTenantId().equals(u.getBranch().getTenantId()) && u.getStore()!=null
                && u.getTenantId().equals(u.getStore().getTenantId())
                && (u.getRole()==EUserRole.ROLE_BRANCH_CASHIER || u.getRole()==EUserRole.ROLE_BRANCH_MANAGER)) {
            var branch = u.getBranch().getId();
            var store = u.getStore().getId();
            if (path.startsWith("/api/shift-reports")) return true; // Register scopes every operation.
            if (method.equals("GET")) {
                if (path.matches("/api/products/store/"+store+"(/search)?")
                        || path.matches("/api/(inventories|orders|refunds)/branch/"+branch+"(/pending)?")
                        || path.equals("/api/profile/me")) return true;
                if (path.matches("/api/orders/[a-f0-9-]{36}") && Boolean.TRUE.equals(db.queryForObject(
                        "select exists(select 1 from orders where id::text=? and branch_id=? and tenant_id=?)",
                        Boolean.class,path.substring(12),branch,u.getTenantId()))) return true;
            }
            if (u.getRole()==EUserRole.ROLE_BRANCH_CASHIER && method.equals("POST")
                    && path.matches("/api/(orders|refunds(/[a-f0-9-]{36}/(approve-return|reject))?)")) return true;
        }
        response.setStatus(403);
        return false;
    }
}
