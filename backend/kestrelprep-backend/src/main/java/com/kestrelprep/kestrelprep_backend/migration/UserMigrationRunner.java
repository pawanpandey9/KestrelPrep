package com.kestrelprep.kestrelprep_backend.migration;

import java.util.List;

import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import com.kestrelprep.kestrelprep_backend.util.UsernameUtils;
import com.mongodb.client.result.UpdateResult;

/**
 * Startup migration runner to ensure database consistency:
 * 1. Checks for duplicate emails. If found, logs them clearly. If none, creates the unique index.
 * 2. Sets is_verified = true for any existing users created prior to OTP verification flow.
 * 3. Initializes token_version = 1 for existing users to support JWT token invalidation on password reset.
 *
 * Restricted to the "api" profile — the worker profile does not connect to MongoDB.
 */
@Component
@Profile("api")
public class UserMigrationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UserMigrationRunner.class);

    private final MongoTemplate mongoTemplate;
    private final UserRepository userRepository;

    public UserMigrationRunner(MongoTemplate mongoTemplate, UserRepository userRepository) {
        this.mongoTemplate = mongoTemplate;
        this.userRepository = userRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            log.info("Starting User collection startup migration...");

            // 1. Check for duplicate emails before attempting unique index creation
            checkDuplicatesAndCreateUniqueIndex();

            // 2. Set is_verified = true and emailVerified = true for existing users
            Query missingVerifiedQuery = new Query(
                    new Criteria().orOperator(
                            Criteria.where("is_verified").exists(false),
                            Criteria.where("is_verified").is(null),
                            Criteria.where("is_verified").is(false)
                    )
            );
            Update setVerifiedUpdate = new Update().set("is_verified", true).set("emailVerified", true);
            UpdateResult verifiedResult = mongoTemplate.updateMulti(
                    missingVerifiedQuery,
                    setVerifiedUpdate,
                    User.class
            );
            if (verifiedResult.getModifiedCount() > 0) {
                log.info("Migrated {} existing user(s) to is_verified = true.", verifiedResult.getModifiedCount());
            }

            // 3. Set token_version = 1L for existing users where token_version is missing or null
            Query missingTokenVersionQuery = new Query(
                    new Criteria().orOperator(
                            Criteria.where("token_version").exists(false),
                            Criteria.where("token_version").is(null)
                    )
            );
            Update setTokenVersionUpdate = new Update().set("token_version", 1L);
            UpdateResult versionResult = mongoTemplate.updateMulti(
                    missingTokenVersionQuery,
                    setTokenVersionUpdate,
                    User.class
            );
            if (versionResult.getModifiedCount() > 0) {
                log.info("Migrated {} existing user(s) to token_version = 1.", versionResult.getModifiedCount());
            }

            // 4. Backfill missing usernames for existing users
            backfillMissingUsernames();

            log.info("User migration check completed successfully.");
        } catch (Exception e) {
            log.error("User startup migration encountered an unexpected error: {}", e.getMessage(), e);
        }
    }

    private void checkDuplicatesAndCreateUniqueIndex() {
        try {
            Aggregation agg = Aggregation.newAggregation(
                    Aggregation.match(Criteria.where("email").ne(null)),
                    Aggregation.group("email").count().as("count").push("_id").as("ids"),
                    Aggregation.match(Criteria.where("count").gt(1))
            );

            AggregationResults<Document> results = mongoTemplate.aggregate(agg, "users", Document.class);
            List<Document> duplicates = results.getMappedResults();

            if (!duplicates.isEmpty()) {
                log.error("Duplicate emails found in 'users' collection! Cannot create unique index on email:");
                for (Document doc : duplicates) {
                    log.error(" -> Email: '{}', Count: {}, Document IDs: {}",
                            doc.get("_id"), doc.get("count"), doc.get("ids"));
                }
                log.warn("Please resolve duplicate email accounts manually to enable the unique email index.");
                return;
            }

            // Check if an index on email already exists (e.g. created by Spring Data or existing DB)
            boolean indexExists = mongoTemplate.indexOps(User.class).getIndexInfo().stream()
                    .anyMatch(info -> info.getIndexFields().stream()
                            .anyMatch(f -> "email".equals(f.getKey())));

            if (!indexExists) {
                mongoTemplate.indexOps(User.class).ensureIndex(
                        new Index().on("email", Sort.Direction.ASC).unique()
                );
                log.info("Unique index on email created successfully.");
            } else {
                log.info("Unique index on email already exists.");
            }
        } catch (Exception e) {
            log.error("Failed to verify or create unique index on email: {}", e.getMessage(), e);
        }
    }

    private void backfillMissingUsernames() {
        try {
            Query missingUsername = new Query(
                    new Criteria().orOperator(
                            Criteria.where("username").exists(false),
                            Criteria.where("username").is(null),
                            Criteria.where("username").is("")
                    )
            );
            List<User> usersWithoutUsername = mongoTemplate.find(missingUsername, User.class);
            for (User u : usersWithoutUsername) {
                u.setUsername(UsernameUtils.generateUniqueUsername(u.getName(), u.getEmail(), userRepository));
                userRepository.save(u);
            }
            if (!usersWithoutUsername.isEmpty()) {
                log.info("Backfilled usernames for {} existing user(s).", usersWithoutUsername.size());
            }
        } catch (Exception e) {
            log.warn("Failed to backfill usernames: {}", e.getMessage());
        }
    }
}
