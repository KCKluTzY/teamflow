package com.teamflow.auth.config;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.teamflow.auth.exception.OriginNotAllowedException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component 
public class OriginCheckInterceptor implements HandlerInterceptor {

    private final Set<String> allowedOrigins;

    public OriginCheckInterceptor(TeamflowSecurityProperties properties) {
        this.allowedOrigins = properties.allowedOrigins().stream()
            .map(origin -> origin.toLowerCase(Locale.ROOT))
            .collect(Collectors.toUnmodifiableSet());
    }

    @Override 
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler ) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
       if (origin == null) {
            origin = originOf(request.getHeader(HttpHeaders.REFERER));
        }

        if (origin == null || !allowedOrigins.contains(origin.toLowerCase(Locale.ROOT))) {
            throw new OriginNotAllowedException();
        }
        return true;
    }
    
    static String originOf(String url) {
        if( url == null || url.isBlank()) {
            return null;
        }
        try{
            URI uri = URI.create(url.strip());
            if(uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
            return uri.getScheme() + "://" + uri.getHost() + port;
        } catch ( IllegalArgumentException e) {
            return null;
        }
    }
}
