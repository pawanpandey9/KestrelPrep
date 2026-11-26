package com.kestrelprep.kestrelprep_backend.dto;

public class AnswerEvaluationRequest {

    private String role;
    private String question;
    private String answer;

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }
}