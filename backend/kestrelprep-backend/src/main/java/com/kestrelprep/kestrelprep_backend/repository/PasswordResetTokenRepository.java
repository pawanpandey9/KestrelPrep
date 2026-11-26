package com.kestrelprep.kestrelprep_backend.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.kestrelprep.kestrelprep_backend.model.PasswordResetToken;

public interface PasswordResetTokenRepository
        extends MongoRepository<PasswordResetToken, String> {

    PasswordResetToken findByTokenHash(String tokenHash);

    void deleteByEmail(String email);
}
