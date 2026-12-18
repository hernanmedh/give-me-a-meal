package com.givemeameal.pantry.adapter.web;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.TreeSet;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import tools.jackson.databind.JsonNode;

public final class CommandFingerprint {
    private static final Pattern DECIMAL = Pattern.compile("-?[0-9]+(?:[.][0-9]+)?");

    private CommandFingerprint() {}

    public static byte[] hash(String method, String route, JsonNode request) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(canonical(method, route, request));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    public static byte[] keyedHash(SecretKey key, String method, String route, JsonNode request) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(canonical(method, route, request));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot calculate command fingerprint", e);
        }
    }

    private static byte[] canonical(String method, String route, JsonNode request) {
        var output = new StringBuilder();
        appendToken(output, method);
        appendToken(output, route);
        appendNode(output, request, false);
        return output.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void appendNode(StringBuilder output, JsonNode node, boolean quantity) {
        if (node.isObject()) {
            output.append('{');
            for (String name : new TreeSet<>(node.propertyNames())) {
                appendToken(output, name);
                appendNode(output, node.get(name), name.equals("quantity"));
            }
            output.append('}');
        } else if (node.isArray()) {
            output.append('[');
            node.forEach(item -> appendNode(output, item, false));
            output.append(']');
        } else if (quantity && node.isTextual() && DECIMAL.matcher(node.asString()).matches()) {
            String normalized = new BigDecimal(node.asString()).stripTrailingZeros().toPlainString();
            appendToken(output, "\"" + normalized + "\"");
        } else {
            appendToken(output, node.toString());
        }
    }

    private static void appendToken(StringBuilder output, String value) {
        output.append(value.length()).append(':').append(value);
    }
}
