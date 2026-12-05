-- V14: Replace fragile @OrderColumn PK with explicit join entity PK,
-- add personal categories (owner_user_id), and add per-user layout preference/placement tables.

-- 1. Fix application_category_link PK so sort_order is a normal mutable column (no swap collisions).
ALTER TABLE application_category_link DROP CONSTRAINT unique_app_category;
ALTER TABLE application_category_link DROP PRIMARY KEY;
ALTER TABLE application_category_link ADD PRIMARY KEY (category_id, application_id);
CREATE INDEX idx_app_cat_link_order ON application_category_link (category_id, sort_order);

-- Normalize existing global default application sort_order values contiguously (0..N-1) per category.
MERGE INTO application_category_link AS target
USING (
    SELECT category_id,
           application_id,
           ROW_NUMBER() OVER (PARTITION BY category_id ORDER BY sort_order ASC, application_id ASC) - 1 AS new_order
    FROM application_category_link
) AS src
ON (target.category_id = src.category_id AND target.application_id = src.application_id)
WHEN MATCHED THEN UPDATE SET target.sort_order = src.new_order;

-- 2. Add owner_user_id to category and scope name uniqueness per owner (NULL = global category).
-- Drop the unnamed single-column UNIQUE constraint on category.name cleanly by recreating the column.
ALTER TABLE category ADD COLUMN name_migrated VARCHAR(255);
UPDATE category SET name_migrated = name;
ALTER TABLE category DROP COLUMN name;
ALTER TABLE category ALTER COLUMN name_migrated RENAME TO name;
ALTER TABLE category ALTER COLUMN name SET NOT NULL;

ALTER TABLE category ADD COLUMN owner_user_id BIGINT NULL;
ALTER TABLE category ADD CONSTRAINT fk_category_owner_user
    FOREIGN KEY (owner_user_id) REFERENCES users(id) ON DELETE CASCADE;
ALTER TABLE category ADD CONSTRAINT uq_category_owner_name
    UNIQUE NULLS NOT DISTINCT (owner_user_id, name);

-- Normalize existing global category sort_order values contiguously (0..N-1).
MERGE INTO category AS target
USING (
    SELECT id,
           ROW_NUMBER() OVER (ORDER BY sort_order ASC, id ASC) - 1 AS new_order
    FROM category
) AS src
ON (target.id = src.id)
WHEN MATCHED THEN UPDATE SET target.sort_order = src.new_order;

-- 3. Per-user category order & optional application_sort_mode override.
CREATE TABLE user_category_preference (
    user_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    application_sort_mode VARCHAR(32) NULL,
    PRIMARY KEY (user_id, category_id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (category_id) REFERENCES category(id) ON DELETE CASCADE
);

CREATE INDEX idx_user_cat_pref_order
    ON user_category_preference (user_id, sort_order);

-- 4. Per-user application-to-category placement & custom app sort_order.
CREATE TABLE user_application_placement (
    user_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, category_id, application_id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (category_id) REFERENCES category(id) ON DELETE CASCADE,
    FOREIGN KEY (application_id) REFERENCES application(id) ON DELETE CASCADE
);

CREATE INDEX idx_user_app_placement_order
    ON user_application_placement (user_id, category_id, sort_order);
