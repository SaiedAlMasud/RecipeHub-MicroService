CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE categories (
    id uuid PRIMARY KEY,
    name varchar(80) NOT NULL,
    slug varchar(80) NOT NULL,
    sort_order integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_categories_name UNIQUE (name),
    CONSTRAINT uq_categories_slug UNIQUE (slug),
    CONSTRAINT ck_categories_slug_format CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

INSERT INTO categories (id, name, slug, sort_order) VALUES
    ('00000000-0000-4000-8000-000000000001', 'Breakfast', 'breakfast', 1),
    ('00000000-0000-4000-8000-000000000002', 'Lunch', 'lunch', 2),
    ('00000000-0000-4000-8000-000000000003', 'Dinner', 'dinner', 3),
    ('00000000-0000-4000-8000-000000000004', 'Dessert', 'dessert', 4),
    ('00000000-0000-4000-8000-000000000005', 'Vegetarian', 'vegetarian', 5);

CREATE TABLE recipes (
    id uuid PRIMARY KEY,
    author_id uuid NOT NULL,
    title varchar(120) NOT NULL,
    description varchar(1000) NOT NULL,
    category_id uuid NOT NULL,
    difficulty varchar(10) NOT NULL,
    prep_minutes integer NOT NULL DEFAULT 0,
    cook_minutes integer NOT NULL DEFAULT 0,
    servings integer NOT NULL,
    cook_tip varchar(500),
    image_url varchar(2048),
    status varchar(12) NOT NULL DEFAULT 'DRAFT',
    featured boolean NOT NULL DEFAULT false,
    featured_rank integer,
    favorite_count integer NOT NULL DEFAULT 0,
    published_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz,
    CONSTRAINT fk_recipes_category FOREIGN KEY (category_id)
        REFERENCES categories (id) ON DELETE RESTRICT,
    CONSTRAINT ck_recipes_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    CONSTRAINT ck_recipes_status CHECK (status IN ('DRAFT', 'PUBLISHED')),
    CONSTRAINT ck_recipes_prep_minutes CHECK (prep_minutes BETWEEN 0 AND 1440),
    CONSTRAINT ck_recipes_cook_minutes CHECK (cook_minutes BETWEEN 0 AND 1440),
    CONSTRAINT ck_recipes_total_minutes CHECK (prep_minutes + cook_minutes > 0),
    CONSTRAINT ck_recipes_servings CHECK (servings BETWEEN 1 AND 100),
    CONSTRAINT ck_recipes_favorite_count CHECK (favorite_count >= 0),
    CONSTRAINT ck_recipes_published_at CHECK (status <> 'PUBLISHED' OR published_at IS NOT NULL),
    CONSTRAINT ck_recipes_featured_rank CHECK (featured_rank IS NULL OR featured_rank > 0)
);

CREATE INDEX idx_recipes_public_listing ON recipes (status, published_at DESC)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_recipes_author_updated ON recipes (author_id, updated_at DESC)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_recipes_category ON recipes (category_id)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_recipes_difficulty ON recipes (difficulty)
    WHERE deleted_at IS NULL AND status = 'PUBLISHED';
CREATE INDEX idx_recipes_popular ON recipes (favorite_count DESC, published_at DESC)
    WHERE deleted_at IS NULL AND status = 'PUBLISHED';
CREATE INDEX idx_recipes_featured_rank ON recipes (featured_rank)
    WHERE featured = true AND deleted_at IS NULL AND status = 'PUBLISHED';
CREATE INDEX idx_recipes_title_trgm ON recipes USING gin (title gin_trgm_ops);
CREATE INDEX idx_recipes_total_minutes ON recipes ((prep_minutes + cook_minutes))
    WHERE status = 'PUBLISHED' AND deleted_at IS NULL;

CREATE TABLE recipe_ingredients (
    id uuid PRIMARY KEY,
    recipe_id uuid NOT NULL,
    position integer NOT NULL,
    quantity numeric(10, 2),
    unit varchar(50),
    item varchar(200) NOT NULL,
    CONSTRAINT fk_recipe_ingredients_recipe FOREIGN KEY (recipe_id)
        REFERENCES recipes (id) ON DELETE CASCADE,
    CONSTRAINT uq_recipe_ingredients_recipe_position UNIQUE (recipe_id, position),
    CONSTRAINT ck_recipe_ingredients_position CHECK (position >= 1),
    CONSTRAINT ck_recipe_ingredients_quantity CHECK (quantity IS NULL OR quantity > 0),
    CONSTRAINT ck_recipe_ingredients_item_not_blank CHECK (char_length(btrim(item)) > 0)
);

CREATE INDEX idx_recipe_ingredients_item_trgm ON recipe_ingredients
    USING gin (lower(item) gin_trgm_ops);
CREATE INDEX idx_recipe_ingredients_recipe_id ON recipe_ingredients (recipe_id);

CREATE TABLE recipe_steps (
    id uuid PRIMARY KEY,
    recipe_id uuid NOT NULL,
    position integer NOT NULL,
    instruction varchar(2000) NOT NULL,
    CONSTRAINT fk_recipe_steps_recipe FOREIGN KEY (recipe_id)
        REFERENCES recipes (id) ON DELETE CASCADE,
    CONSTRAINT uq_recipe_steps_recipe_position UNIQUE (recipe_id, position),
    CONSTRAINT ck_recipe_steps_position CHECK (position >= 1),
    CONSTRAINT ck_recipe_steps_instruction_not_blank CHECK (char_length(btrim(instruction)) > 0)
);

CREATE INDEX idx_recipe_steps_recipe_id ON recipe_steps (recipe_id);

-- Curated synthetic seed content for the MVP home and browse experience.
-- Author IDs correspond to disabled synthetic profiles seeded by auth-service
-- V3__synthetic_author_profiles.sql; there is no cross-database FK.
INSERT INTO recipes (
    id, author_id, title, description, category_id, difficulty,
    prep_minutes, cook_minutes, servings, cook_tip, image_url, status,
    featured, featured_rank, favorite_count, published_at, created_at, updated_at
) VALUES
    ('10000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000001',
     'Shorshe Ilish',
     'Hilsa steaks simmered in a sharp, silky mustard sauce.',
     '00000000-0000-4000-8000-000000000003', 'MEDIUM',
     15, 25, 4, 'Do not grind the mustard for too long or it turns bitter.',
     NULL, 'PUBLISHED', true, 1, 18,
     '2026-12-20T10:00:00Z', '2026-12-20T09:00:00Z', '2026-12-24T10:00:00Z'),
    ('10000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000002',
     'Masala Chai Oats',
     'Creamy morning oats steeped with cardamom, cinnamon, and black tea.',
     '00000000-0000-4000-8000-000000000001', 'EASY',
     5, 10, 2, 'Toast the spices for a few seconds before adding the oats.',
     NULL, 'PUBLISHED', true, 2, 12,
     '2026-12-18T08:00:00Z', '2026-12-18T07:30:00Z', '2026-12-22T09:00:00Z'),
    ('10000000-0000-4000-8000-000000000003', 'a0000000-0000-4000-8000-000000000003',
     'Roasted Tomato Lentil Bowl',
     'Warm lentils with blistered tomatoes, herbs, and a bright lemon drizzle.',
     '00000000-0000-4000-8000-000000000005', 'EASY',
     10, 20, 4, 'Finish with lemon off the heat so the herbs stay fresh.',
     NULL, 'PUBLISHED', true, 3, 7,
     '2026-12-15T12:00:00Z', '2026-12-15T11:00:00Z', '2026-12-21T12:00:00Z'),
    ('10000000-0000-4000-8000-000000000004', 'a0000000-0000-4000-8000-000000000004',
     'Date and Cardamom Cake',
     'A soft, warmly spiced cake with date caramel and toasted walnuts.',
     '00000000-0000-4000-8000-000000000004', 'HARD',
     20, 50, 8, 'Let the cake cool briefly before releasing it from the tin.',
     NULL, 'PUBLISHED', true, 4, 3,
     '2026-12-10T16:00:00Z', '2026-12-10T15:00:00Z', '2026-12-19T16:00:00Z');

INSERT INTO recipe_ingredients (id, recipe_id, position, quantity, unit, item) VALUES
    ('20000000-0000-4000-8000-000000000001', '10000000-0000-4000-8000-000000000001', 1, 4, NULL, 'hilsa (ilish) steaks'),
    ('20000000-0000-4000-8000-000000000002', '10000000-0000-4000-8000-000000000001', 2, 3, 'tbsp', 'mustard seeds, soaked'),
    ('20000000-0000-4000-8000-000000000003', '10000000-0000-4000-8000-000000000001', 3, 0.5, 'tsp', 'turmeric powder'),
    ('20000000-0000-4000-8000-000000000004', '10000000-0000-4000-8000-000000000001', 4, NULL, NULL, 'salt, to taste'),
    ('20000000-0000-4000-8000-000000000005', '10000000-0000-4000-8000-000000000001', 5, 2, 'tbsp', 'mustard oil'),
    ('20000000-0000-4000-8000-000000000006', '10000000-0000-4000-8000-000000000002', 1, 1, 'cup', 'rolled oats'),
    ('20000000-0000-4000-8000-000000000007', '10000000-0000-4000-8000-000000000002', 2, 2, 'cup', 'milk'),
    ('20000000-0000-4000-8000-000000000008', '10000000-0000-4000-8000-000000000002', 3, 1, 'tsp', 'black tea leaves'),
    ('20000000-0000-4000-8000-000000000009', '10000000-0000-4000-8000-000000000002', 4, 3, NULL, 'green cardamom pods'),
    ('20000000-0000-4000-8000-000000000010', '10000000-0000-4000-8000-000000000002', 5, 1, 'tbsp', 'honey'),
    ('20000000-0000-4000-8000-000000000011', '10000000-0000-4000-8000-000000000003', 1, 1, 'cup', 'red lentils'),
    ('20000000-0000-4000-8000-000000000012', '10000000-0000-4000-8000-000000000003', 2, 2, 'cup', 'cherry tomatoes'),
    ('20000000-0000-4000-8000-000000000013', '10000000-0000-4000-8000-000000000003', 3, 1, 'tbsp', 'olive oil'),
    ('20000000-0000-4000-8000-000000000014', '10000000-0000-4000-8000-000000000003', 4, 1, NULL, 'lemon'),
    ('20000000-0000-4000-8000-000000000015', '10000000-0000-4000-8000-000000000003', 5, NULL, NULL, 'fresh parsley, to taste'),
    ('20000000-0000-4000-8000-000000000016', '10000000-0000-4000-8000-000000000004', 1, 200, 'g', 'pitted dates'),
    ('20000000-0000-4000-8000-000000000017', '10000000-0000-4000-8000-000000000004', 2, 150, 'g', 'unsalted butter'),
    ('20000000-0000-4000-8000-000000000018', '10000000-0000-4000-8000-000000000004', 3, 200, 'g', 'all-purpose flour'),
    ('20000000-0000-4000-8000-000000000019', '10000000-0000-4000-8000-000000000004', 4, 3, NULL, 'eggs'),
    ('20000000-0000-4000-8000-000000000020', '10000000-0000-4000-8000-000000000004', 5, 1, 'tsp', 'ground cardamom'),
    ('20000000-0000-4000-8000-000000000021', '10000000-0000-4000-8000-000000000004', 6, 80, 'g', 'toasted walnuts');

INSERT INTO recipe_steps (id, recipe_id, position, instruction) VALUES
    ('30000000-0000-4000-8000-000000000001', '10000000-0000-4000-8000-000000000001', 1, 'Rub the fish with turmeric and salt and leave it to marinate for 10 minutes.'),
    ('30000000-0000-4000-8000-000000000002', '10000000-0000-4000-8000-000000000001', 2, 'Blend the soaked mustard seeds with a splash of water into a smooth paste.'),
    ('30000000-0000-4000-8000-000000000003', '10000000-0000-4000-8000-000000000001', 3, 'Warm the mustard oil, add the mustard paste and a little water, then slide in the fish.'),
    ('30000000-0000-4000-8000-000000000004', '10000000-0000-4000-8000-000000000001', 4, 'Cover and simmer gently for 15 minutes until the fish is cooked through and the sauce is silky.'),
    ('30000000-0000-4000-8000-000000000005', '10000000-0000-4000-8000-000000000002', 1, 'Crush the cardamom pods and warm them with the milk and tea leaves in a small pan.'),
    ('30000000-0000-4000-8000-000000000006', '10000000-0000-4000-8000-000000000002', 2, 'Strain the spiced milk, return it to the pan, and stir in the oats.'),
    ('30000000-0000-4000-8000-000000000007', '10000000-0000-4000-8000-000000000002', 3, 'Simmer for 6 to 8 minutes until creamy, then sweeten with honey.'),
    ('30000000-0000-4000-8000-000000000008', '10000000-0000-4000-8000-000000000003', 1, 'Rinse the lentils and simmer in 2 cups of water until tender, about 15 minutes.'),
    ('30000000-0000-4000-8000-000000000009', '10000000-0000-4000-8000-000000000003', 2, 'Roast the tomatoes with olive oil in a hot oven until blistered.'),
    ('30000000-0000-4000-8000-000000000010', '10000000-0000-4000-8000-000000000003', 3, 'Fold the tomatoes through the lentils, finish with lemon and parsley, and serve warm.'),
    ('30000000-0000-4000-8000-000000000011', '10000000-0000-4000-8000-000000000004', 1, 'Preheat the oven to 180C and line a 20cm cake tin.'),
    ('30000000-0000-4000-8000-000000000012', '10000000-0000-4000-8000-000000000004', 2, 'Blend the dates with a little hot water into a smooth paste.'),
    ('30000000-0000-4000-8000-000000000013', '10000000-0000-4000-8000-000000000004', 3, 'Cream the butter and date paste, beat in the eggs, then fold in the flour, cardamom, and walnuts.'),
    ('30000000-0000-4000-8000-000000000014', '10000000-0000-4000-8000-000000000004', 4, 'Bake for 45 to 50 minutes until a skewer comes out clean.');
