package com.recipehub.auth.registration;

import java.net.URI;
import java.net.URISyntaxException;

public final class AvatarUrlPolicy {

    public static final int MAX_LENGTH = 2048;

    private AvatarUrlPolicy() {
    }

    public static boolean isValid(String value) {
        if (value == null) {
            return true;
        }
        if (value.isEmpty() || value.length() > MAX_LENGTH) {
            return false;
        }
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException exception) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null
                || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            return false;
        }
        if (!uri.isAbsolute() || uri.isOpaque()) {
            return false;
        }
        return uri.getHost() != null && !uri.getHost().isBlank();
    }
}
