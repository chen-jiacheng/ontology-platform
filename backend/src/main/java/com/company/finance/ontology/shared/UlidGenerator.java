package com.company.finance.ontology.shared;

import java.security.SecureRandom;
import java.time.Clock;
import java.math.BigInteger;
import org.springframework.stereotype.Component;

@Component
public class UlidGenerator {
    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public UlidGenerator(Clock clock) {
        this.clock = clock;
    }

    public String next() {
        byte[] bytes = new byte[16];
        long timestamp = clock.millis();
        for (int i = 5; i >= 0; i--) {
            bytes[i] = (byte) timestamp;
            timestamp >>>= 8;
        }
        byte[] entropy = new byte[10];
        random.nextBytes(entropy);
        System.arraycopy(entropy, 0, bytes, 6, entropy.length);

        char[] output = new char[26];
        BigInteger value = new BigInteger(1, bytes);
        BigInteger radix = BigInteger.valueOf(32);
        for (int index = output.length - 1; index >= 0; index--) {
            BigInteger[] quotientAndRemainder = value.divideAndRemainder(radix);
            output[index] = ALPHABET[quotientAndRemainder[1].intValue()];
            value = quotientAndRemainder[0];
        }
        return new String(output);
    }
}
