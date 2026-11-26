package com.kestrelprep.kestrelprep_backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;

import com.mongodb.client.MongoClients;

/**
 * MongoDB configuration - restricted to the "api" profile.
 * The worker profile excludes MongoDB autoconfiguration entirely; it only needs
 * Redis (idempotency) and Kafka (consumer) — no Mongo credentials required.
 */
@Configuration
@Profile({"api", "default"})
public class MongoConfig {

    @Value("${spring.data.mongodb.uri:mongodb://localhost:27017/kestrelprep}")
    private String mongoUri;

    /**
     * Primary MongoDB database factory. URI comes from the MONGODB_URI environment variable,
     * which must include auth credentials and the database name in production.
     * Example: mongodb://user:pass@mongo:27017/kestrelprep?authSource=admin
     */
    @Bean
    public MongoDatabaseFactory mongoDatabaseFactory() {
        return new SimpleMongoClientDatabaseFactory(MongoClients.create(mongoUri), "kestrelprep");
    }
}