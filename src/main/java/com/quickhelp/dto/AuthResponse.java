package com.quickhelp.dto;

public class AuthResponse {
    private boolean success = true;
    private String message;
    private String token;
    private UserProfileDto user;

    public AuthResponse() {}

    public AuthResponse(String message, String token, UserProfileDto user) {
        this.message = message;
        this.token = token;
        this.user = user;
    }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public UserProfileDto getUser() { return user; }
    public void setUser(UserProfileDto user) { this.user = user; }
}
