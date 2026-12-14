package com.kestrelprep.kestrelprep_backend.model;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "users")
public class User {

    @Id
    private String id;

    private String name;

    @Indexed(unique = true, sparse = true)
    private String username;

    @Indexed(unique = true)
    private String email;

    private String password;
    private String targetRole;
    private String role;

    @Field("is_verified")
    private Boolean isVerified = false;

    private boolean emailVerified = false;

    @Field("token_version")
    private Long tokenVersion = 1L;

    /** GridFS file ID for the user's profile picture */
    private String profileImageId;

    /** GridFS file ID for the user's resume */
    private String resumeId;

    /** Original filename of the uploaded resume */
    private String resumeName;

    /** Daily check-in streak tracking */
    private int currentStreak = 0;

    private int longestStreak = 0;

    private String lastCheckInDate;

    private List<String> checkInDates = new ArrayList<>();

    public User() {
    }

    public User(String id, String email, String password, String name, Boolean isVerified, Long tokenVersion) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.name = name;
        this.isVerified = isVerified;
        this.tokenVersion = tokenVersion;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getTargetRole() {
        return targetRole;
    }

    public void setTargetRole(String targetRole) {
        this.targetRole = targetRole;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public boolean isVerified() {
        // Treat null isVerified as true for legacy users
        return isVerified == null ? true : isVerified;
    }

    public void setVerified(boolean verified) {
        this.isVerified = verified;
        this.emailVerified = verified;
    }

    public Boolean getIsVerified() {
        return isVerified();
    }

    public void setIsVerified(Boolean isVerified) {
        this.isVerified = (isVerified == null ? true : isVerified);
        this.emailVerified = this.isVerified;
    }

    public boolean isEmailVerified() {
        return isVerified();
    }

    public void setEmailVerified(boolean emailVerified) {
        setVerified(emailVerified);
    }

    public Long getTokenVersion() {
        return tokenVersion == null ? 1L : tokenVersion;
    }

    public void setTokenVersion(Long tokenVersion) {
        this.tokenVersion = (tokenVersion == null ? 1L : tokenVersion);
    }

    public String getProfileImageId() {
        return profileImageId;
    }

    public void setProfileImageId(String profileImageId) {
        this.profileImageId = profileImageId;
    }

    public String getResumeId() {
        return resumeId;
    }

    public void setResumeId(String resumeId) {
        this.resumeId = resumeId;
    }

    public String getResumeName() {
        return resumeName;
    }

    public void setResumeName(String resumeName) {
        this.resumeName = resumeName;
    }

    public int getCurrentStreak() {
        return currentStreak;
    }

    public void setCurrentStreak(int currentStreak) {
        this.currentStreak = currentStreak;
    }

    public int getLongestStreak() {
        return longestStreak;
    }

    public void setLongestStreak(int longestStreak) {
        this.longestStreak = longestStreak;
    }

    public String getLastCheckInDate() {
        return lastCheckInDate;
    }

    public void setLastCheckInDate(String lastCheckInDate) {
        this.lastCheckInDate = lastCheckInDate;
    }

    public List<String> getCheckInDates() {
        if (checkInDates == null) {
            checkInDates = new ArrayList<>();
        }
        return checkInDates;
    }

    public void setCheckInDates(List<String> checkInDates) {
        this.checkInDates = checkInDates != null ? checkInDates : new ArrayList<>();
    }
}