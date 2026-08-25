package com.smbc.raft.core.date;

import java.time.LocalDate;

/**
 * Resolves logical date profiles (e.g. TODAY, T-1, MONTH_END) into concrete dates.
 */
public class DateManager {

    private String dateProfile;

    public LocalDate resolve(String profileName) {
        // TODO: resolve profile name via DateProfiles
        return LocalDate.now();
    }

    /**
     * Called by {@code DataTransformer} — not shown in any screenshot yet, so this is a
     * placeholder to keep that class compiling.
     */
    public void setDateProfile(String dateProfile) {
        this.dateProfile = dateProfile;
    }

    /**
     * Called by {@code DataTransformer} to resolve columns starting with "TODAY" (e.g.
     * "TODAY", "TODAY+1", "TODAY-5") into a concrete date string — not shown in any
     * screenshot yet, so this is a placeholder to keep that class compiling.
     */
    public String calculateDate(String column) {
        // TODO: parse offsets like "TODAY+1"/"TODAY-5" and format per dateProfile
        return LocalDate.now().toString();
    }
}
