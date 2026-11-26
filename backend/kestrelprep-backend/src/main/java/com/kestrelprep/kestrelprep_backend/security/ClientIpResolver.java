package com.kestrelprep.kestrelprep_backend.security;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;

@Component
public class ClientIpResolver {

    @Value("${security.trusted.proxies:${TRUSTED_PROXIES:}}")
    private String trustedProxiesRaw;

    private Set<String> trustedProxies = Collections.emptySet();

    @PostConstruct
    public void init() {
        if (trustedProxiesRaw != null && !trustedProxiesRaw.isBlank()) {
            this.trustedProxies = Arrays.stream(trustedProxiesRaw.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(ClientIpResolver::normalize)
                    .collect(Collectors.toSet());
        }
    }

    public void setTrustedProxies(Set<String> proxies) {
        this.trustedProxies = proxies == null
                ? Collections.emptySet()
                : proxies.stream().map(ClientIpResolver::normalize).collect(Collectors.toSet());
    }

    /**
     * Trusts X-Forwarded-For ONLY if the immediate peer is in TRUSTED_PROXIES,
     * and returns the right-most untrusted hop.
     */
    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unresolved";
        }
        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "unresolved";
        }

        String immediatePeer = normalize(remoteAddr.trim());
        if (!trustedProxies.contains(immediatePeer)) {
            return immediatePeer;
        }

        String xff = request.getHeader("X-Forwarded-For");
        if (xff == null || xff.isBlank()) {
            return immediatePeer;
        }

        String[] hops = xff.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String hop = normalize(hops[i].trim());
            if (!hop.isEmpty() && !trustedProxies.contains(hop)) {
                return hop;
            }
        }
        return normalize(hops[0].trim());
    }

    private static String normalize(String ip) {
        if (ip == null) return "";
        if (ip.equals("::1") || ip.equals("0:0:0:0:0:0:0:1")) return "127.0.0.1";
        if (ip.startsWith("::ffff:")) return ip.substring(7);
        return ip;
    }
}