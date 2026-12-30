package com.recipehub.auth.throttle;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {

    public static final String TRUSTED_CLIENT_IP_HEADER = "X-Real-IP";

    public String resolve(HttpServletRequest request) {
        List<String> values = Collections.list(
                request.getHeaders(TRUSTED_CLIENT_IP_HEADER));
        if (values.size() == 1) {
            String candidate = values.get(0).trim();
            String canonical = canonicalIpLiteral(candidate);
            if (canonical != null) {
                return canonical;
            }
        }
        return request.getRemoteAddr();
    }

    private static String canonicalIpLiteral(String value) {
        if (value.isEmpty()) {
            return null;
        }
        if (value.indexOf(':') >= 0) {
            if (!value.matches("[0-9a-fA-F:.]+")) {
                return null;
            }
            try {
                InetAddress address = InetAddress.getByName(value);
                return address instanceof Inet6Address ? address.getHostAddress() : null;
            } catch (UnknownHostException exception) {
                return null;
            }
        }
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3 || !part.matches("[0-9]+")) {
                return null;
            }
            if (Integer.parseInt(part) > 255) {
                return null;
            }
        }
        return value;
    }
}
