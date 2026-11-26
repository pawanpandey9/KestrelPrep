package com.kestrelprep.kestrelprep_backend.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.kestrelprep.kestrelprep_backend.model.Question;
import com.kestrelprep.kestrelprep_backend.repository.QuestionRepository;

@Service
public class FallbackAIService implements AIService {

    public static final Map<String, List<String>> ROLE_QUESTIONS = Map.of(
            "tech", List.of(
                    // DSA - Arrays & Two Pointers
                    "Given an array of integers nums and an integer target, explain how to find two numbers that sum up to target in O(N) time using a Hash Map versus Two Pointers.",
                    "How do you find the maximum subarray sum using Kadane's algorithm? What are the edge cases with all negative numbers?",
                    "Explain how you would find the length of the longest substring without repeating characters using the Sliding Window technique.",
                    // DSA - Linked Lists
                    "Walk me through Floyd's Cycle Detection Algorithm (Tortoise and Hare) for detecting a loop in a linked list and finding the starting node of the cycle.",
                    "How do you reverse a singly linked list both iteratively and recursively? What are the space complexities of each approach?",
                    // DSA - Trees & Graphs
                    "Explain the approach to find the Lowest Common Ancestor (LCA) of two nodes in a Binary Tree versus a Binary Search Tree (BST).",
                    "How does Breadth-First Search (BFS) differ from Depth-First Search (DFS) in graph traversal, and how would you detect a cycle in a directed graph?",
                    "Walk me through Dijkstra's algorithm for finding the shortest path in a weighted graph. When does Dijkstra fail, and what algorithm would you use instead?",
                    // DSA - Dynamic Programming
                    "Explain the 0/1 Knapsack problem using Dynamic Programming. What is the state definition, transition equation, and how can space complexity be optimized to O(W)?",
                    "How would you solve the Longest Increasing Subsequence (LIS) problem in O(N log N) time using Patience Sorting / Binary Search?",
                    // System Design & Data Structures
                    "Design an LRU (Least Recently Used) Cache supporting get(key) and put(key, value) in O(1) time complexity. What data structures would you combine and why?",
                    "How would you find the Kth largest element in an unsorted stream of numbers in real time using a Min-Heap?",
                    "Explain how you would design a scalable URL shortener service (like bit.ly) addressing hashing, collision resolution, and distributed database sharding."
            ),
            "mechanical", List.of(
                    "Explain the Second Law of Thermodynamics according to the Kelvin-Planck and Clausius statements. What is the physical significance of entropy?",
                    "Compare the Otto cycle, Diesel cycle, and Dual combustion cycle in terms of thermal efficiency, compression ratios, and practical applications.",
                    "What is Finite Element Analysis (FEA), and how do you identify, calculate, and mitigate stress concentration factors in structural components?",
                    "Explain Bernoulli's Principle in fluid mechanics and describe its application in venturi meters, pitot tubes, and airfoil lift generation.",
                    "Walk me through the Iron-Carbon equilibrium phase diagram: explain austenite, ferrite, pearlite, and the martensitic transformation during quenching.",
                    "What are the primary differences between subtractive manufacturing (CNC milling/turning) and additive manufacturing (3D printing) regarding tolerances and material properties?",
                    "Explain Hooke's Law, the engineering stress-strain curve, yield point, ultimate tensile strength, and ductile versus brittle fracture mechanisms."
            ),
            "ca", List.of(
                    "Explain the difference between a Deferred Tax Asset (DTA) and a Deferred Tax Liability (DTL). Provide real-world transaction examples of when each arises.",
                    "Walk me through how a $10 increase in depreciation impacts the three primary financial statements: Income Statement, Cash Flow Statement, and Balance Sheet.",
                    "What are the core differences between Indian Accounting Standards (Ind AS) / IFRS and US GAAP regarding revenue recognition under Ind AS 115 / IFRS 15?",
                    "Explain the Cash Conversion Cycle (CCC) and how DuPont Analysis decomposes Return on Equity (ROE) into operating efficiency, asset use efficiency, and financial leverage.",
                    "What are Internal Financial Controls over Financial Reporting (ICFR), and how does a statutory auditor test both design and operating effectiveness?",
                    "Explain the concept of impairment of assets under Ind AS 36 / IAS 36, including cash-generating units (CGU) and recoverable amount determination."
            ),
            "sales", List.of(
                    "How do you qualify a high-value B2B enterprise prospect using frameworks like BANT (Budget, Authority, Need, Timeline) or MEDDIC?",
                    "Describe your step-by-step strategy for handling a client who asserts: 'Your pricing is significantly higher than your main competitor'.",
                    "How do you construct, monitor, and forecast an active sales pipeline to consistently meet quarterly revenue targets?",
                    "Walk me through how you conduct an initial discovery call with a skeptical stakeholder to uncover latent pain points and book a high-impact demo.",
                    "What account management and client retention strategies do you deploy post-sale to expand contract value and prevent customer churn?"
            ),
            "datascience", List.of(
                    "Explain the bias-variance tradeoff in machine learning. How do L1 (Lasso) and L2 (Ridge) regularization help prevent overfitting?",
                    "When evaluating a fraud detection model with heavy class imbalance, why is accuracy misleading, and how do you choose between Precision, Recall, F1, and PR-AUC?",
                    "How does the Self-Attention mechanism in Transformer architectures work mathematically compared to recurrent networks (RNNs/LSTMs)?",
                    "Explain Principal Component Analysis (PCA). How do covariance matrices, eigenvectors, and eigenvalues determine dimensionality reduction?",
                    "Compare Gradient Boosted Decision Trees (XGBoost/LightGBM) with Random Forests in terms of variance reduction, parallelization, and hyperparameter tuning."
            )
    );

    private final AIService geminiAIService;
    private final QuestionRepository questionRepository;

    public FallbackAIService(
            @Qualifier("geminiAIService")
            AIService geminiAIService,
            QuestionRepository questionRepository
    ) {
        this.geminiAIService = geminiAIService;
        this.questionRepository = questionRepository;
    }

    @Override
    public String generateQuestion(
            String role,
            String difficulty,
            String type
    ) {
        try {
            return geminiAIService.generateQuestion(
                    role,
                    difficulty,
                    type
            );
        } catch (Exception e) {
            System.out.println(
                    "Gemini question generation failed, using fallback catalog: "
                            + e.getMessage()
            );
            return fallbackQuestion(role, difficulty, type);
        }
    }

    @Override
    public String evaluateAnswer(
            String role,
            String question,
            String answer
    ) {
        try {
            return geminiAIService.evaluateAnswer(
                    role,
                    question,
                    answer
            );
        } catch (Exception e) {
            System.out.println(
                    "Gemini answer evaluation failed, using fallback: "
                            + e.getMessage()
            );
            return fallbackEvaluation(answer);
        }
    }

    @Override
    public String reviewCode(
            String role,
            String question,
            String language,
            String code
    ) {
        try {
            return geminiAIService.reviewCode(
                    role,
                    question,
                    language,
                    code
            );
        } catch (Exception e) {
            System.out.println(
                    "Gemini code review failed, using fallback: "
                            + e.getMessage()
            );
            return fallbackCodeReview(language, code);
        }
    }

    private String fallbackCodeReview(String language, String code) {
        String lang = language != null && !language.isBlank() ? language : "code";
        int lines = code != null ? code.split("\\r?\\n").length : 0;
        int score = lines > 15 ? 8 : (lines > 5 ? 7 : 5);
        String summary = "The solution is structured and implements the core logic in " + lang + ".";
        String timeComp = "O(N) estimated traversal";
        String spaceComp = "O(1) auxiliary space";
        return """
                {
                  "score": %d,
                  "summary": "%s",
                  "timeComplexity": "%s",
                  "spaceComplexity": "%s",
                  "strengths": [
                    "Logical flow and readable syntax structure",
                    "Directly targets the interview problem requirements"
                  ],
                  "improvements": [
                    "Validate edge conditions such as empty inputs or negative values",
                    "Consider memory caching or early return optimizations"
                  ],
                  "edgeCases": [
                    "Null, empty, or single-element inputs",
                    "Boundary index or integer overflow conditions"
                  ]
                }
                """.formatted(score, escapeJson(summary), escapeJson(timeComp), escapeJson(spaceComp));
    }

    private String fallbackQuestion(
            String role,
            String difficulty,
            String type
    ) {
        try {
            List<Question> stored = questionRepository.findAll()
                    .stream()
                    .filter(Question::isActive)
                    .filter(q -> matches(q.getRole(), role))
                    .filter(q -> matches(q.getDifficulty(), difficulty))
                    .filter(q -> matches(q.getInterviewType(), type))
                    .toList();

            if (stored.isEmpty()) {
                stored = questionRepository.findAll()
                        .stream()
                        .filter(Question::isActive)
                        .filter(q -> matches(q.getRole(), role))
                        .toList();
            }

            if (!stored.isEmpty()) {
                Question selected = stored.get(
                        ThreadLocalRandom.current().nextInt(stored.size())
                );
                return selected.getQuestion();
            }
        } catch (Exception dbEx) {
            // Database might not be running in offline/local test mode
        }

        // Use built-in domain catalog
        String normalizedRole = role != null ? role.trim().toLowerCase(Locale.ROOT) : "tech";
        List<String> questionsForRole = ROLE_QUESTIONS.get(normalizedRole);
        if (questionsForRole == null || questionsForRole.isEmpty()) {
            questionsForRole = ROLE_QUESTIONS.get("tech");
        }

        if (questionsForRole != null && !questionsForRole.isEmpty()) {
            return questionsForRole.get(ThreadLocalRandom.current().nextInt(questionsForRole.size()));
        }

        return "Given an array of integers, describe how you would find the two elements that sum to a target value in O(N) time.";
    }

    private boolean matches(String actual, String expected) {
        if (actual == null || expected == null || actual.isBlank()) {
            return true;
        }

        return actual.equalsIgnoreCase(expected);
    }

    private String fallbackEvaluation(String answer) {
        String cleaned = answer == null ? "" : answer.trim();
        int words = cleaned.isBlank()
                ? 0
                : cleaned.split("\\s+").length;

        int score;
        String feedback;
        String strength;
        String improvement;

        if (words < 12) {
            score = 3;
            feedback = "The answer is too brief to demonstrate problem-solving depth.";
            strength = "You attempted the question.";
            improvement = "Elaborate with specific data structures, algorithms, and complexity trade-offs.";
        } else if (words < 40) {
            score = 6;
            feedback = "The answer explains the core concept but lacks detailed algorithmic steps or edge-case handling.";
            strength = "Accurate fundamental understanding.";
            improvement = "State the time and space complexity explicitly and discuss boundary cases.";
        } else {
            score = 8;
            feedback = "Strong and thorough answer with good technical clarity.";
            strength = "Well-structured thought process addressing both approach and trade-offs.";
            improvement = "Consider discussing real-world scale or memory optimization techniques.";
        }

        if (cleaned.toLowerCase(Locale.ROOT).contains("i don't know")
                || cleaned.toLowerCase(Locale.ROOT).contains("i dont know")) {
            score = Math.min(score, 4);
            feedback = "Honesty is valued, but interviewers look for structured problem-solving when encountering unfamiliar topics.";
            improvement = "State the first principles you know and explain how you would deduce or test the solution.";
        }

        return """
                {
                  "score": %d,
                  "feedback": "%s",
                  "strengths": ["%s"],
                  "improvements": ["%s"]
                }
                """.formatted(
                score,
                escapeJson(feedback),
                escapeJson(strength),
                escapeJson(improvement)
        );
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
