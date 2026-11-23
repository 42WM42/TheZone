package com.gaming.thezone;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(unique = true, nullable = false)
    private String email;
    
    @Column(unique = true, nullable = false)
    private String username;
    
    @Column(nullable = false)
    private String password;
    
    private String role;
    private boolean banned;
    private String profilePictureUrl;
    
    @Column(length = 1000)
    private String description;
    
    // Profile Customization Colors
    private String profileBackgroundColor = "#121212";
    private String profileTextColor = "#ffffff";

    // --- Getters and Setters ---
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public boolean isBanned() { return banned; }
    public void setBanned(boolean banned) { this.banned = banned; }
    public String getProfilePictureUrl() { return profilePictureUrl; }
    public void setProfilePictureUrl(String profilePictureUrl) { this.profilePictureUrl = profilePictureUrl; }
    
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    
    public String getProfileBackgroundColor() { return profileBackgroundColor; }
    public void setProfileBackgroundColor(String profileBackgroundColor) { this.profileBackgroundColor = profileBackgroundColor; }
    public String getProfileTextColor() { return profileTextColor; }
    public void setProfileTextColor(String profileTextColor) { this.profileTextColor = profileTextColor; }
}