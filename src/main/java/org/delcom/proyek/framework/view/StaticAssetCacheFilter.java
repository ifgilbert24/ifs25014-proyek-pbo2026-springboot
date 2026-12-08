package org.delcom.proyek.framework.view;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Sets long-lived immutable cache headers on versioned and static Vaadin frontend assets.
 */
@Component
public class StaticAssetCacheFilter extends OncePerRequestFilter {

    private static final String IMMUTABLE_CACHE_CONTROL = "public, max-age=31536000, immutable";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!isCacheableAssetRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setHeader(HttpHeaders.CACHE_CONTROL, IMMUTABLE_CACHE_CONTROL);
        HttpServletResponse wrapped = new HttpServletResponseWrapper(response) {
            @Override
            public void setHeader(String name, String value) {
                if (HttpHeaders.CACHE_CONTROL.equalsIgnoreCase(name)) {
                    super.setHeader(name, IMMUTABLE_CACHE_CONTROL);
                    return;
                }
                super.setHeader(name, value);
            }

            @Override
            public void addHeader(String name, String value) {
                if (HttpHeaders.CACHE_CONTROL.equalsIgnoreCase(name)) {
                    return;
                }
                super.addHeader(name, value);
            }
        };
        filterChain.doFilter(request, wrapped);
    }

    private static boolean isCacheableAssetRequest(HttpServletRequest request) {
        String method = request.getMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
            return false;
        }
        String uri = request.getRequestURI();
        if (uri == null) {
            return false;
        }
        if (uri.startsWith("/VAADIN/build/")
                || uri.startsWith("/aura/")
                || uri.startsWith("/icons/")
                || uri.startsWith("/uploads/")) {
            return true;
        }
        String query = request.getQueryString();
        return "/styles.css".equals(uri) && query != null && query.contains("v-c=");
    }
}
