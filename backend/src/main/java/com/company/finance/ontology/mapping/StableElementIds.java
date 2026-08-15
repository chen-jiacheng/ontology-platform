package com.company.finance.ontology.mapping;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class StableElementIds {
    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();

    private StableElementIds() {
    }

    public static String of(String kind, String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest((kind + ":" + key).getBytes(StandardCharsets.UTF_8));
            BigInteger number = new BigInteger(1, digest);
            BigInteger radix = BigInteger.valueOf(32);
            StringBuilder value = new StringBuilder(26);
            for (int i = 0; i < 26; i++) {
                BigInteger[] parts = number.divideAndRemainder(radix);
                value.append(ALPHABET[parts[1].intValue()]);
                number = parts[0];
            }
            return value.reverse().toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
