package com.kestrelprep.kestrelprep_backend.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.kestrelprep.kestrelprep_backend.model.EmailVerificationToken;

public interface EmailVerificationTokenRepository
        extends MongoRepository<EmailVerificationToken, String> {

    EmailVerificationToken findByTokenHash(String tokenHash);

    void deleteByEmail(String email);
}
