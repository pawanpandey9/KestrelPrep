package com.kestrelprep.kestrelprep_backend.model;

public class InterviewQuestion {

    private String question;

    private String answer;

    private double score;

    private String feedback;

    private String[] strengths;

    private String[] improvements;

    public InterviewQuestion() {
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

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
    }

    public String getFeedback() {
        return feedback;
    }

    public void setFeedback(String feedback) {
        this.feedback = feedback;
    }

    public String[] getStrengths() {
        return strengths;
    }

    public void setStrengths(String[] strengths) {
        this.strengths = strengths;
    }

    public String[] getImprovements() {
        return improvements;
    }

    public void setImprovements(String[] improvements) {
        this.improvements = improvements;
    }
}