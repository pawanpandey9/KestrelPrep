package com.kestrelprep.kestrelprep_backend.service;

import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreakServiceTest {

    private AtomicInteger saveCount;
    private StreakService streakService;

    @BeforeEach
    void setUp() {
        saveCount = new AtomicInteger(0);
        UserRepository userRepository = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> {
                    if ("save".equals(method.getName()) && args != null && args.length == 1) {
                        saveCount.incrementAndGet();
                        return args[0];
                    }
                    return null;
                }
        );
        streakService = new StreakService(userRepository);
    }

    @Test
    @DisplayName("First check-in starts streak at 1 and marks checkedInToday")
    void firstCheckInStartsStreakAtOne() {
        User user = new User();
        user.setEmail("alex@example.com");

        Map<String, Object> result = streakService.checkIn(user, ZoneOffset.UTC);

        assertEquals(1, result.get("currentStreak"));
        assertEquals(1, result.get("longestStreak"));
        assertEquals(true, result.get("checkedInToday"));
        assertEquals(false, result.get("alreadyCheckedIn"));
        assertEquals(1, result.get("totalCheckIns"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> days = (List<Map<String, Object>>) result.get("recentDays");
        assertEquals(7, days.size());
        assertTrue((Boolean) days.get(6).get("checkedIn"));
        assertEquals(1, saveCount.get());
    }

    @Test
    @DisplayName("Consecutive day check-in increments streak and updates longestStreak")
    void consecutiveCheckInIncrementsStreak() {
        LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        User user = new User();
        user.setCurrentStreak(4);
        user.setLongestStreak(4);
        user.setLastCheckInDate(yesterday.toString());
        user.getCheckInDates().add(yesterday.toString());

        Map<String, Object> result = streakService.checkIn(user, ZoneOffset.UTC);

        assertEquals(5, result.get("currentStreak"));
        assertEquals(5, result.get("longestStreak"));
        assertEquals(true, result.get("checkedInToday"));
        assertEquals(false, result.get("alreadyCheckedIn"));
        assertEquals(2, result.get("totalCheckIns"));
        assertEquals(1, saveCount.get());
    }

    @Test
    @DisplayName("Missed day resets currentStreak to 1 while preserving longestStreak")
    void missedDayResetsCurrentStreakPreservingLongest() {
        LocalDate threeDaysAgo = LocalDate.now(ZoneOffset.UTC).minusDays(3);
        User user = new User();
        user.setCurrentStreak(7);
        user.setLongestStreak(10);
        user.setLastCheckInDate(threeDaysAgo.toString());

        Map<String, Object> before = streakService.getStreakStatus(user, ZoneOffset.UTC);
        assertEquals(0, before.get("currentStreak"));
        assertEquals(10, before.get("longestStreak"));
        assertFalse((Boolean) before.get("checkedInToday"));

        Map<String, Object> after = streakService.checkIn(user, ZoneOffset.UTC);
        assertEquals(1, after.get("currentStreak"));
        assertEquals(10, after.get("longestStreak"));
        assertEquals(true, after.get("checkedInToday"));
    }

    @Test
    @DisplayName("Repeat check-in on same day is idempotent")
    void repeatCheckInSameDayIsIdempotent() {
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        User user = new User();
        user.setCurrentStreak(3);
        user.setLongestStreak(5);
        user.setLastCheckInDate(today);
        user.getCheckInDates().add(today);

        Map<String, Object> result = streakService.checkIn(user, ZoneOffset.UTC);

        assertEquals(3, result.get("currentStreak"));
        assertEquals(5, result.get("longestStreak"));
        assertEquals(true, result.get("checkedInToday"));
        assertEquals(true, result.get("alreadyCheckedIn"));
        assertEquals(0, saveCount.get());
    }
}
