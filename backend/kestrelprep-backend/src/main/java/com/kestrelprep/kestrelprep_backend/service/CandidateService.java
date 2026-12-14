package com.kestrelprep.kestrelprep_backend.service;

import com.kestrelprep.kestrelprep_backend.model.Interview;
import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import com.kestrelprep.kestrelprep_backend.repository.InterviewRepository;
import com.kestrelprep.kestrelprep_backend.util.UsernameUtils;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Provides privacy-safe candidate discovery and public profile analytics
 * (target role, streak stats, roles practiced, and completed interview summaries).
 */
@Service
public class CandidateService {

    private static final int MAX_SEARCH_RESULTS = 12;

    private final UserRepository userRepository;
    private final InterviewRepository interviewRepository;
    private final MongoTemplate mongoTemplate;
    private final StreakService streakService;

    public CandidateService(
            UserRepository userRepository,
            InterviewRepository interviewRepository,
            MongoTemplate mongoTemplate,
            StreakService streakService
    ) {
        this.userRepository = userRepository;
        this.interviewRepository = interviewRepository;
        this.mongoTemplate = mongoTemplate;
        this.streakService = streakService;
    }

    /**
     * Searches candidates by username, full name, or target role.
     * Never returns private fields such as email, password, or resume IDs.
     */
    public List<Map<String, Object>> searchCandidates(String rawQuery) {
        String trimmed = rawQuery == null ? "" : rawQuery.trim();
        String normalizedHandle = UsernameUtils.normalize(trimmed);

        List<User> matched;
        if (trimmed.isEmpty()) {
            matched = userRepository.findTop20By();
        } else {
            String escapedRaw = Pattern.quote(trimmed);
            String escapedHandle = Pattern.quote(normalizedHandle != null ? normalizedHandle : trimmed);

            Query query = new Query(
                    new Criteria().orOperator(
                            Criteria.where("username").regex(escapedHandle, "i"),
                            Criteria.where("name").regex(escapedRaw, "i"),
                            Criteria.where("targetRole").regex(escapedRaw, "i")
                    )
            ).limit(MAX_SEARCH_RESULTS);
            matched = executeUserSearchQuery(query);

            // Fallback for legacy users without a persisted username field matching derived handle
            if (matched.isEmpty() && normalizedHandle != null && !normalizedHandle.isEmpty()) {
                matched = userRepository.findTop20By().stream()
                        .filter(u -> UsernameUtils.displayUsername(u).toLowerCase(Locale.ROOT).contains(normalizedHandle)
                                || (u.getName() != null && u.getName().toLowerCase(Locale.ROOT).contains(trimmed.toLowerCase(Locale.ROOT))))
                        .limit(MAX_SEARCH_RESULTS)
                        .toList();
            }
        }

        List<Map<String, Object>> results = new ArrayList<>();
        for (User user : matched) {
            if (results.size() >= MAX_SEARCH_RESULTS) {
                break;
            }
            List<Interview> interviews = getUserInterviewsSafe(user);
            results.add(toSearchCard(user, interviews));
        }
        return results;
    }

    /**
     * Resolves a candidate by username (case-insensitive) or user ID
     * and returns their public profile, role performance summary, and interview list.
     */
    public Optional<Map<String, Object>> getCandidateProfile(String identifier) {
        User user = resolveCandidate(identifier);
        if (user == null) {
            return Optional.empty();
        }

        List<Interview> interviews = getUserInterviewsSafe(user);
        int totalInterviews = interviews.size();
        double avgScore = totalInterviews > 0
                ? roundOneDecimal(interviews.stream().mapToDouble(Interview::getOverallScore).average().orElse(0.0))
                : 0.0;
        double bestScore = totalInterviews > 0
                ? roundOneDecimal(interviews.stream().mapToDouble(Interview::getOverallScore).max().orElse(0.0))
                : 0.0;

        // Group interviews by role to highlight which roles the candidate is performing in
        Map<String, RoleSummaryAccumulator> byRole = new LinkedHashMap<>();
        for (Interview interview : interviews) {
            String roleKey = (interview.getRole() != null && !interview.getRole().isBlank())
                    ? interview.getRole().trim()
                    : "General";
            byRole.computeIfAbsent(roleKey, k -> new RoleSummaryAccumulator(roleKey))
                    .add(interview);
        }

        List<Map<String, Object>> rolesPracticed = new ArrayList<>();
        for (RoleSummaryAccumulator acc : byRole.values()) {
            rolesPracticed.add(acc.toMap());
        }

        List<Map<String, Object>> interviewSummaries = new ArrayList<>();
        for (Interview interview : interviews) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", interview.getId());
            item.put("role", interview.getRole());
            item.put("difficulty", interview.getDifficulty());
            item.put("interviewType", interview.getInterviewType());
            item.put("overallScore", roundOneDecimal(interview.getOverallScore()));
            item.put("questionCount", interview.getQuestions() != null ? interview.getQuestions().size() : 0);
            item.put("createdAt", interview.getCreatedAt());
            interviewSummaries.add(item);
        }

        Map<String, Object> streakStatus = streakService.getStreakStatus(user, ZoneOffset.UTC);

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("id", user.getId());
        profile.put("username", UsernameUtils.displayUsername(user));
        profile.put("name", user.getName());
        profile.put("targetRole", user.getTargetRole());
        profile.put("hasProfileImage", user.getProfileImageId() != null && !user.getProfileImageId().isBlank());
        profile.put("currentStreak", streakStatus.get("currentStreak"));
        profile.put("longestStreak", streakStatus.get("longestStreak"));
        profile.put("totalCheckIns", streakStatus.get("totalCheckIns"));
        profile.put("totalInterviews", totalInterviews);
        profile.put("averageScore", avgScore);
        profile.put("bestScore", bestScore);
        profile.put("rolesPracticed", rolesPracticed);
        profile.put("interviews", interviewSummaries);

        return Optional.of(profile);
    }

    protected List<User> executeUserSearchQuery(Query query) {
        return mongoTemplate.find(query, User.class);
    }

    public User resolveCandidateById(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        return userRepository.findById(id).orElse(null);
    }

    private User resolveCandidate(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return null;
        }
        String normalized = UsernameUtils.normalize(identifier);
        if (normalized != null && !normalized.isEmpty()) {
            User byUsername = userRepository.findByUsernameIgnoreCase(normalized);
            if (byUsername != null) {
                return byUsername;
            }
        }
        Optional<User> byId = userRepository.findById(identifier.trim());
        if (byId.isPresent()) {
            return byId.get();
        }
        // Legacy fallback: match derived displayUsername
        if (normalized != null) {
            for (User u : userRepository.findTop20By()) {
                if (normalized.equalsIgnoreCase(UsernameUtils.displayUsername(u))) {
                    return u;
                }
            }
        }
        return null;
    }

    private List<Interview> getUserInterviewsSafe(User user) {
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            return List.of();
        }
        List<Interview> list = interviewRepository.findByUserEmailOrderByCreatedAtDesc(user.getEmail());
        return list != null ? list : List.of();
    }

    private Map<String, Object> toSearchCard(User user, List<Interview> interviews) {
        int totalInterviews = interviews.size();
        double avgScore = totalInterviews > 0
                ? roundOneDecimal(interviews.stream().mapToDouble(Interview::getOverallScore).average().orElse(0.0))
                : 0.0;

        List<String> rolesPracticed = interviews.stream()
                .map(Interview::getRole)
                .filter(r -> r != null && !r.isBlank())
                .distinct()
                .toList();

        Map<String, Object> card = new LinkedHashMap<>();
        card.put("id", user.getId());
        card.put("username", UsernameUtils.displayUsername(user));
        card.put("name", user.getName());
        card.put("targetRole", user.getTargetRole());
        card.put("hasProfileImage", user.getProfileImageId() != null && !user.getProfileImageId().isBlank());
        card.put("currentStreak", streakService.getEffectiveStreak(user, ZoneOffset.UTC));
        card.put("totalInterviews", totalInterviews);
        card.put("averageScore", avgScore);
        card.put("rolesPracticed", rolesPracticed);
        return card;
    }

    private static double roundOneDecimal(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    private static final class RoleSummaryAccumulator {
        private final String role;
        private int count = 0;
        private double scoreSum = 0.0;
        private double bestScore = 0.0;
        private LocalDateTime lastPracticedAt;

        private RoleSummaryAccumulator(String role) {
            this.role = role;
        }

        private void add(Interview interview) {
            count++;
            double score = interview.getOverallScore();
            scoreSum += score;
            if (score > bestScore) {
                bestScore = score;
            }
            if (lastPracticedAt == null || (interview.getCreatedAt() != null && interview.getCreatedAt().isAfter(lastPracticedAt))) {
                lastPracticedAt = interview.getCreatedAt();
            }
        }

        private Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("role", role);
            map.put("count", count);
            map.put("averageScore", count > 0 ? roundOneDecimal(scoreSum / count) : 0.0);
            map.put("bestScore", roundOneDecimal(bestScore));
            map.put("lastPracticedAt", lastPracticedAt);
            return map;
        }
    }
}
