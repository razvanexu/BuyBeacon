package com.buybeacon.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {

    private static final String CLOUDFLARE_IP_HEADER = "CF-Connecting-IP";

    public String resolve(HttpServletRequest request) {
        String cloudflareIp = request.getHeader(CLOUDFLARE_IP_HEADER);
        return cloudflareIp == null || cloudflareIp.isBlank() ? request.getRemoteAddr() : cloudflareIp;
    }
}
