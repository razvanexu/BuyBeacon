package com.buybeacon.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

@Component
public class ClientIpResolver {

    private static final String CLOUDFLARE_IP_HEADER = "CF-Connecting-IP";
    private static final int IPV6_BYTES = 16;
    private static final int IPV6_NETWORK_BYTES = 8;

    public String resolve(HttpServletRequest request) {
        String cloudflareIp = request.getHeader(CLOUDFLARE_IP_HEADER);
        return clientOf(cloudflareIp == null || cloudflareIp.isBlank() ? request.getRemoteAddr() : cloudflareIp);
    }

    private String clientOf(String address) {
        if (!address.contains(":")) {
            return address;
        }
        try {
            byte[] bytes = InetAddress.getByName(address).getAddress();
            if (bytes.length != IPV6_BYTES) {
                return InetAddress.getByAddress(bytes).getHostAddress();
            }
            Arrays.fill(bytes, IPV6_NETWORK_BYTES, IPV6_BYTES, (byte) 0);
            return InetAddress.getByAddress(bytes).getHostAddress() + "/64";
        } catch (UnknownHostException e) {
            return address;
        }
    }
}
