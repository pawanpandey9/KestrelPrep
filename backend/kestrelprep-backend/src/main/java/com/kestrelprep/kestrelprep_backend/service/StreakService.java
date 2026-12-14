package com.kestrelprep.kestrelprep_backend.service;

import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Computes and updates daily check-in streaks for candidates.
 */
@Service
public class StreakService {

    private static final int RECENT_DAYS_WINDOW = 7;
    private static final int MAX_STORED_DATES = 365;
    private static final DateTimeFormatter DAY_LABEL_FMT = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH);

    private final UserRepository userRepository;

    public StreakService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Resolves an optional IANA timezone string safely, defaulting to UTC. */
    public ZoneId resolveZone(String timeZone) {
        if (timeZone == null || timeZone.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(timeZone.trim());
        } catch (Exception e) {
            return ZoneOffset.UTC;
        }
    }

    /** Returns the user's current streak summary without modifying state. */
    public Map<String, Object> getStreakStatus(User user, ZoneId zoneId) {
        return buildStatusMap(user, zoneId, false);
    }

    /**
     * Records a daily check-in for today in the given timezone.
     * Idempotent when called multiple times on the same calendar day.
     */
    public Map<String, Object> checkIn(User user, ZoneId zoneId) {
        LocalDate today = LocalDate.now(zoneId);
        String todayStr = today.toString();
        String yesterdayStr = today.minusDays(1).toString();

        if (todayStr.equals(user.getLastCheckInDate())) {
            // Ensure today's date is present in checkInDates even for legacy/migrated docs
            if (!user.getCheckInDates().contains(todayStr)) {
                user.getCheckInDates().add(todayStr);
                userRepository.save(user);
            }
            return buildStatusMap(user, zoneId, true);
        }

        int nextStreak = yesterdayStr.equals(user.getLastCheckInDate())
                ? Math.max(1, user.getCurrentStreak() + 1)
                : 1;

        user.setCurrentStreak(nextStreak);
        user.setLongestStreak(Math.max(user.getLongestStreak(), nextStreak));
        user.setLastCheckInDate(todayStr);

        List<String> dates = user.getCheckInDates();
        if (!dates.contains(todayStr)) {
            dates.add(todayStr);
            if (dates.size() > MAX_STORED_DATES) {
                dates = new ArrayList<>(dates.subList(dates.size() - MAX_STORED_DATES, dates.size()));
                user.setCheckInDates(dates);
            }
        }

        userRepository.save(user);
        return buildStatusMap(user, zoneId, false);
    }

    /** Returns the effective active streak (0 if last check-in was before yesterday). */
    public int getEffectiveStreak(User user, ZoneId zoneId) {
        LocalDate lastDate = parseDate(user.getLastCheckInDate());
        if (lastDate == null) {
            return 0;
        }
        LocalDate today = LocalDate.now(zoneId);
        LocalDate yesterday = today.minusDays(1);
        if (lastDate.equals(today) || lastDate.equals(yesterday)) {
            return Math.max(0, user.getCurrentStreak());
        }
        return 0;
    }

    private Map<String, Object> buildStatusMap(User user, ZoneId zoneId, boolean alreadyCheckedIn) {
        LocalDate today = LocalDate.now(zoneId);
        String todayStr = today.toString();
        boolean checkedInToday = todayStr.equals(user.getLastCheckInDate());
        int effectiveStreak = getEffectiveStreak(user, zoneId);

        Set<String> checkedDates = new HashSet<>(user.getCheckInDates());
        if (user.getLastCheckInDate() != null && !user.getLastCheckInDate().isBlank()) {
            checkedDates.add(user.getLastCheckInDate());
        }

        List<Map<String, Object>> recentDays = new ArrayList<>();
        for (int i = RECENT_DAYS_WINDOW - 1; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            String iso = day.toString();
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("date", iso);
            entry.put("label", day.format(DAY_LABEL_FMT));
            entry.put("checkedIn", checkedDates.contains(iso));
            entry.put("isToday", i == 0);
            recentDays.add(entry);
        }

        Map<String, Object> status = new LinkedHashMap<>();
        status.put("currentStreak", effectiveStreak);
        status.put("longestStreak", Math.max(user.getLongestStreak(), effectiveStreak));
        status.put("checkedInToday", checkedInToday);
        status.put("alreadyCheckedIn", alreadyCheckedIn);
        status.put("lastCheckInDate", user.getLastCheckInDate());
        status.put("totalCheckIns", checkedDates.size());
        status.put("recentDays", recentDays);
        return status;
    }

    private LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
