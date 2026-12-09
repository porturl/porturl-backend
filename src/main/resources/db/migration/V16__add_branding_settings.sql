-- V16__add_branding_settings.sql

CREATE TABLE branding_settings (
    id BIGINT PRIMARY KEY,
    app_name VARCHAR(255),
    logo VARCHAR(512),
    color_source VARCHAR(32),
    predefined_palette VARCHAR(64),
    custom_color VARCHAR(16),
    allow_user_color_override BOOLEAN
);
