package com.smbc.raft.core.helper;

import org.apache.commons.lang3.RandomStringUtils;

import java.time.Instant;

public class IDGenerator {

    public String generateReference(String type, int length) {
        String reference = null;
        if (type.equals("Alphanumeric")) {
            reference = getAlphaNumericString(length);
        } else if (type.equals("ALPHANUMERIC")) {
            reference = getAlphaNumericString(length).toUpperCase();
        } else if (type.equals("Alphabetic")) {
            reference = getAlphabeticalString(length);
        } else if (type.equals("ALPHABETIC")) {
            reference = getAlphabeticalString(length).toUpperCase();
        } else if (type.equals("Numeric")) {
            reference = getNumericString(length);
        }
        return reference;
    }

    public String getAlphaNumericString(int length) {
        return RandomStringUtils.randomAlphanumeric(length).toUpperCase();
    }

    public String getAlphabeticalString(int length) { return RandomStringUtils.randomAlphabetic(length); }

    public String getEpoch() { return String.valueOf(Instant.now().toEpochMilli()); }

    public String getNumericString(int length) {
        // we do not want a String starting with 0 as GIN trims it while storing the origin reference
        String randomString = RandomStringUtils.randomNumeric(length);
        while (randomString.startsWith("0")) {
            randomString = RandomStringUtils.randomNumeric(length);
        }
        return randomString;
    }
}
