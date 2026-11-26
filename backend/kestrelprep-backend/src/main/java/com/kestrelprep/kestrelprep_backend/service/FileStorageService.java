package com.kestrelprep.kestrelprep_backend.service;

import com.mongodb.client.gridfs.model.GridFSFile;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * Stores and retrieves binary files (profile pictures, resumes) in MongoDB GridFS.
 *
 * Uses only GridFsTemplate (which already implements GridFsOperations)
 * to avoid a missing-bean error from injecting the interface separately.
 */
@Service
public class FileStorageService {

    private final GridFsTemplate gridFsTemplate;

    public FileStorageService(GridFsTemplate gridFsTemplate) {
        this.gridFsTemplate = gridFsTemplate;
    }

    /**
     * Store a file in GridFS and return its new ObjectId as a String.
     * If oldFileId is non-null the old file is deleted first.
     */
    public String store(MultipartFile file, String oldFileId) throws IOException {
        // Delete previous version if present
        if (oldFileId != null && !oldFileId.isBlank()) {
            try {
                gridFsTemplate.delete(
                    new Query(Criteria.where("_id").is(new ObjectId(oldFileId)))
                );
            } catch (Exception ignored) {
                // If deletion fails we still store the new file
            }
        }

        ObjectId id = gridFsTemplate.store(
            file.getInputStream(),
            file.getOriginalFilename(),
            file.getContentType()
        );
        return id.toHexString();
    }

    /**
     * Retrieve the raw bytes of a GridFS file by its hex ID.
     * Returns null if the file is not found.
     */
    public byte[] retrieve(String fileId) throws IOException {
        GridFSFile gridFsFile = gridFsTemplate.findOne(
            new Query(Criteria.where("_id").is(new ObjectId(fileId)))
        );

        if (gridFsFile == null) {
            return null;
        }

        try (InputStream is = gridFsTemplate.getResource(gridFsFile).getInputStream()) {
            return is.readAllBytes();
        }
    }

    /**
     * Retrieve the content-type of a stored file.
     * Falls back to application/octet-stream if unknown.
     */
    public String getContentType(String fileId) {
        GridFSFile gridFsFile = gridFsTemplate.findOne(
            new Query(Criteria.where("_id").is(new ObjectId(fileId)))
        );
        if (gridFsFile == null || gridFsFile.getMetadata() == null) {
            return "application/octet-stream";
        }
        Object ct = gridFsFile.getMetadata().get("_contentType");
        return ct != null ? ct.toString() : "application/octet-stream";
    }
}
