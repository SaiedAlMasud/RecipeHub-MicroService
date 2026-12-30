package com.recipehub.auth.profile;

public class UpdateProfileRequest {

    private boolean displayNamePresent;
    private String displayName;
    private boolean avatarUrlPresent;
    private String avatarUrl;

    public UpdateProfileRequest() {
    }

    public boolean isDisplayNamePresent() {
        return displayNamePresent;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayNamePresent = true;
        this.displayName = displayName == null ? null : displayName.trim();
    }

    public boolean isAvatarUrlPresent() {
        return avatarUrlPresent;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrlPresent = true;
        this.avatarUrl = avatarUrl == null ? null : avatarUrl.trim();
    }
}
