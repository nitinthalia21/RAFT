package com.smbc.raft.core.date;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.java.Log;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Getter
@Log
public class DateManager {

    private DateProfiles dateProfiles;

    public void setDateFormat(String dateFormat) { this.dateFormat = dateFormat; }

    private String dateFormat;

    private HashMap<String, LocalDate> dateCache = new HashMap<>();

    public void setDateProfile(String profile) { dateFormat = dateProfiles.getDateProfile(profile); }

    public DateManager() {
        dateProfiles = new DateProfiles();
        dateFormat = dateProfiles.getDateProfile("Default"); // default date profile is XML
        dateCache.put("Current Date", LocalDate.now());
    }

    @Setter
    List<LocalDate> holidays;
    List<DayOfWeek> weekendDays = Arrays.asList(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

    public void setCurrentDate(String currentDate) {
        DateTimeFormatter pattern = DateTimeFormatter.ofPattern(this.dateFormat);
        dateCache.put("Current Date", LocalDate.parse(currentDate, pattern));
    }

    public String calculateDate(String suppliedDate) {
        if (dateCache.get(suppliedDate) != null) {
            DateTimeFormatter pattern = DateTimeFormatter.ofPattern(this.dateFormat);
            return dateCache.get(suppliedDate).format(pattern).toString();
        }

        String suppliedDateUpperCase = suppliedDate.toUpperCase();
        LocalDate calculatedDate = null;

        if (suppliedDateUpperCase.equals("T") || suppliedDateUpperCase.equals("TODAY")) {
            calculatedDate = dateCache.get("Current Date");
        } else {
            calculatedDate = processOffset(suppliedDateUpperCase);
        }

        assert calculatedDate != null;
        dateCache.put(suppliedDate, calculatedDate);
        DateTimeFormatter pattern = DateTimeFormatter.ofPattern(this.dateFormat);
        return calculatedDate.format(pattern).toString();
    }

    private LocalDate processOffset(String suppliedDate) {
        LocalDate calculatedDate = dateCache.get("Current Date");
        suppliedDate = suppliedDate.replaceAll("\\s+", ""); // removing all the white spaces from the string
        Pattern pattern = Pattern.compile("\\+[0-9]+.|-[0-9]+.|\\+[0-9]|\\-[0-9]");
        Matcher matcher = pattern.matcher(suppliedDate);
        while (matcher.find()) {
            String dateOffset = matcher.group(0);
            if (dateOffset.endsWith("C")) {
                calculatedDate = calculatedDate.plusDays(Integer.valueOf(dateOffset.replace("C", "")));
            } else if (dateOffset.endsWith("W")) {
                calculatedDate = calculatedDate.plusWeeks(Integer.valueOf(dateOffset.replace("W", "")));
            } else if (dateOffset.endsWith("M")) {
                calculatedDate = calculatedDate.plusMonths(Integer.valueOf(dateOffset.replace("M", "")));
            } else if (dateOffset.endsWith("Y")) {
                calculatedDate = calculatedDate.plusYears(Integer.valueOf(dateOffset.replace("Y", "")));
            } else if (Integer.valueOf(dateOffset) > 0 || Integer.valueOf(dateOffset) < 0) {
                calculatedDate = offsetBusinessDays(calculatedDate, dateOffset);
            }
        }

        return calculatedDate;
    }

    private LocalDate offsetBusinessDays(LocalDate date, String offset) {
        LocalDate result = date;
        int addedDays = 0;
        int singleDayToOffset = (offset.startsWith("+")) ? 1 : -1;
        int daysToOffset = Math.abs(Integer.valueOf(offset));
        while (addedDays < daysToOffset) {
            result = result.plusDays(singleDayToOffset);
            if (!(result.getDayOfWeek() == DayOfWeek.SATURDAY || result.getDayOfWeek() == DayOfWeek.SUNDAY)) {
                ++addedDays;
            }
        }
        return result;
    }

    public String getCurrentTimeStamp() { return Instant.now().toString(); }

    public String getCurrentTimeStampInFormat(String format) {
        LocalDateTime today = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format);
        return today.format(formatter);
    }

    public boolean isOlderThenMinutes(String timestamp, int minutes) {
        Instant now = Instant.now();
        Instant timestampInst = Instant.parse(timestamp);
        boolean isOlder = false;

        // find timestamp of given minutes before
        Instant updatedNowTimestamp = now.minus(Duration.ofMinutes(minutes));
        if (timestampInst.isBefore(updatedNowTimestamp)) {
            isOlder = true;
        }
        return isOlder;
    }

    public String getDateInFormat(String days, String format) {
        String formattedDate = null;
        LocalDate today = LocalDate.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format);
        if (days.equals("T")) {
            formattedDate = today.format(formatter);
        } else if (days.startsWith("T+")) {
            String[] daysArr = days.split("\\+");
            int noOfDays = Integer.parseInt(daysArr[daysArr.length - 1]);
            LocalDate newDate = today.plusDays(noOfDays);
            DayOfWeek dayOfWeek = newDate.getDayOfWeek();
            while (dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY) {
                newDate = newDate.plusDays(1);
                dayOfWeek = newDate.getDayOfWeek();
            }
            formattedDate = newDate.format(formatter);
        }
        return formattedDate;
    }
}
