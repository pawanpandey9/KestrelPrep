package com.kestrelprep.kestrelprep_backend.service;

import com.kestrelprep.kestrelprep_backend.model.Interview;
import com.kestrelprep.kestrelprep_backend.model.InterviewQuestion;
import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import com.kestrelprep.kestrelprep_backend.repository.InterviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Query;

import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CandidateServiceTest {

    private Map<String, User> usersByUsername;
    private Map<String, List<Interview>> interviewsByEmail;
    private List<User> queryResultUsers;
    private CandidateService candidateService;

    @BeforeEach
    void setUp() {
        usersByUsername = new HashMap<>();
        interviewsByEmail = new HashMap<>();
        queryResultUsers = List.of();

        UserRepository userRepository = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "findByUsernameIgnoreCase":
                            return args != null && args.length == 1 && args[0] != null
                                    ? usersByUsername.get(((String) args[0]).toLowerCase())
                                    : null;
                        case "findTop20By":
                            return queryResultUsers;
                        case "findById":
                            return Optional.empty();
                        default:
                            return null;
                    }
                }
        );

        InterviewRepository interviewRepository = (InterviewRepository) Proxy.newProxyInstance(
                InterviewRepository.class.getClassLoader(),
                new Class<?>[]{InterviewRepository.class},
                (proxy, method, args) -> {
                    if ("findByUserEmailOrderByCreatedAtDesc".equals(method.getName())
                            && args != null && args.length == 1) {
                        return interviewsByEmail.getOrDefault(args[0], List.of());
                    }
                    return List.of();
                }
        );

        StreakService streakService = new StreakService(userRepository);
        candidateService = new CandidateService(userRepository, interviewRepository, null, streakService) {
            @Override
            protected List<User> executeUserSearchQuery(Query query) {
                return queryResultUsers;
            }
        };
    }

    @Test
    @DisplayName("Search candidates returns non-sensitive fields and interview metrics")
    void searchCandidatesExcludesSensitiveFields() {
        User alice = new User();
        alice.setId("u1");
        alice.setName("Alice Sharma");
        alice.setUsername("alice_dev");
        alice.setEmail("alice@private.example");
        alice.setPassword("secret-hash");
        alice.setTargetRole("Technology");
        alice.setCurrentStreak(4);
        alice.setLastCheckInDate(LocalDate.now(ZoneOffset.UTC).toString());

        Interview i1 = new Interview();
        i1.setId("int1");
        i1.setUserEmail("alice@private.example");
        i1.setRole("tech");
        i1.setDifficulty("Medium");
        i1.setInterviewType("Technical");
        i1.setOverallScore(8.5);
        i1.setCreatedAt(LocalDateTime.now());

        queryResultUsers = List.of(alice);
        interviewsByEmail.put("alice@private.example", List.of(i1));

        List<Map<String, Object>> results = candidateService.searchCandidates("@alice");

        assertEquals(1, results.size());
        Map<String, Object> card = results.get(0);
        assertEquals("alice_dev", card.get("username"));
        assertEquals("Alice Sharma", card.get("name"));
        assertEquals("Technology", card.get("targetRole"));
        assertEquals(4, card.get("currentStreak"));
        assertEquals(1, card.get("totalInterviews"));
        assertEquals(8.5, card.get("averageScore"));
        assertFalse(card.containsKey("email"));
        assertFalse(card.containsKey("password"));
    }

    @Test
    @DisplayName("Get candidate profile aggregates roles practiced and interview history without leaking email")
    void getCandidateProfileAggregatesRolesAndInterviews() {
        User bob = new User();
        bob.setId("u2");
        bob.setName("Bob Patel");
        bob.setUsername("bob_ca");
        bob.setEmail("bob@private.example");
        bob.setTargetRole("CA / Finance");
        bob.setCurrentStreak(2);
        bob.setLongestStreak(5);
        bob.setLastCheckInDate(LocalDate.now(ZoneOffset.UTC).toString());

        Interview i1 = new Interview();
        i1.setId("int1");
        i1.setRole("ca");
        i1.setDifficulty("Hard");
        i1.setInterviewType("Technical");
        i1.setOverallScore(9.0);
        i1.setQuestions(List.of(new InterviewQuestion()));
        i1.setCreatedAt(LocalDateTime.now().minusDays(1));

        Interview i2 = new Interview();
        i2.setId("int2");
        i2.setRole("ca");
        i2.setDifficulty("Medium");
        i2.setInterviewType("Behavioral");
        i2.setOverallScore(7.0);
        i2.setQuestions(List.of(new InterviewQuestion(), new InterviewQuestion()));
        i2.setCreatedAt(LocalDateTime.now());

        usersByUsername.put("bob_ca", bob);
        interviewsByEmail.put("bob@private.example", List.of(i2, i1));

        Optional<Map<String, Object>> opt = candidateService.getCandidateProfile("@bob_ca");
        assertTrue(opt.isPresent());
        Map<String, Object> profile = opt.get();

        assertEquals("bob_ca", profile.get("username"));
        assertEquals(2, profile.get("totalInterviews"));
        assertEquals(8.0, profile.get("averageScore"));
        assertEquals(9.0, profile.get("bestScore"));
        assertFalse(profile.containsKey("email"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> roles = (List<Map<String, Object>>) profile.get("rolesPracticed");
        assertEquals(1, roles.size());
        assertEquals("ca", roles.get(0).get("role"));
        assertEquals(2, roles.get(0).get("count"));
        assertEquals(8.0, roles.get(0).get("averageScore"));
        assertEquals(9.0, roles.get(0).get("bestScore"));
    }
}
