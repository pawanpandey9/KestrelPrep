package com.kestrelprep.kestrelprep_backend.repository;

import com.kestrelprep.kestrelprep_backend.model.Interview;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface InterviewRepository extends MongoRepository<Interview, String> {

    List<Interview> findByUserEmailOrderByCreatedAtDesc(String userEmail);
}