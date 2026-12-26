package com.weslie.portfolio.api;

public final class APIConstants {

    private APIConstants() {}

    private static final String API = "/api";
    private static final String VERSION = "/v1";

    public static final String BASE_URL = API + VERSION;
    public static final String ADMIN = BASE_URL + "/admin";

    // Public endpoints
    public static final String PUBLIC_API = BASE_URL + "/public";
    public static final String PORTFOLIO = BASE_URL + "/portfolio";
    public static final String PUBLIC_PROJECT = BASE_URL + "/projects";
    public static final String PUBLIC_MEDIA = PUBLIC_API + "/media";
    public static final String LEGACY_PUBLIC_MEDIA = BASE_URL + "/media";
    public static final String WESMIND = BASE_URL + "/wesmind";

    // Admin endpoints
    public static final String AUTH = ADMIN + "/auth";
    public static final String PROJECT = ADMIN + "/projects";
    public static final String TECHNOLOGY = ADMIN + "/technologies";
    public static final String CERTIFICATION = ADMIN + "/certifications";
    public static final String EDUCATION = ADMIN + "/education";
    public static final String MEDIA = ADMIN + "/media";
    public static final String TECHNOLOGY_CATEGORY = ADMIN + "/technology-categories";
    public static final String PROFILE = ADMIN + "/profiles";
    public static final String SOCIAL_LINK = ADMIN + "/social-links";
    public static final String EXPERIENCE = ADMIN + "/experiences";
    public static final String RESUME = ADMIN + "/resumes";

    public static final class Media {
        public static final String UPLOAD = APIConstants.MEDIA + "/uploads";
        public static final String STORAGE_CHECK = APIConstants.MEDIA+ "/storage/check";
        public static final String GET_FILE_BY_ID = APIConstants.MEDIA+ "/{id}";
        public static final String DOWNLOAD_FILE_BY_ID = APIConstants.MEDIA+ "/{id}/download";
        public static final String DELETE_FILE_BY_ID = APIConstants.MEDIA+ "/{id}";
        public static final String CLEANUP = APIConstants.MEDIA + "/cleanup";
    }

    public static final class Project {
        public static final String PUBLISH = "/{id}/publish";
        public static final String UNPUBLISH = "/{id}/unpublish";
    }

    public static final class Resume {
        public static final String GET_RESUME_BY_ID = "/{id}";
        public static final String ACTIVATE_RESUME_BY_ID = "/{id}/activate";
        public static final String DEACTIVATE_RESUME_BY_ID = "/{id}/deactivate";
    }
}
