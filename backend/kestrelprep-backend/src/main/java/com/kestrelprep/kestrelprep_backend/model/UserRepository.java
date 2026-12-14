package com.kestrelprep.kestrelprep_backend.model;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface UserRepository extends MongoRepository<User, String> {

    User findByEmail(String email);

    User findByUsernameIgnoreCase(String username);

    List<User> findTop20By();
}