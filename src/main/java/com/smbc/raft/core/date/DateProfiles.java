package com.smbc.raft.core.date;

import java.util.HashMap;

public class DateProfiles {

    private HashMap<String, String> profileType;

    public DateProfiles() {
        profileType = new HashMap<>();
        profileType.put("Default", "yyyy-MM-dd");
        profileType.put("XML", "yyyy-MM-dd");
        profileType.put("TE", "dd-MMM-yyyy");
        profileType.put("TE-CAPTURE", "dd/MM/yy");
        profileType.put("SWIFT", "yyyyMMdd");
    }

    public String getDateProfile(String profile) { return profileType.get(profile); }
}
