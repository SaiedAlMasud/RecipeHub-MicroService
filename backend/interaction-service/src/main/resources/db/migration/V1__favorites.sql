CREATE TABLE favorites (
    user_id uuid NOT NULL,
    recipe_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_favorites PRIMARY KEY (user_id, recipe_id)
);

CREATE INDEX idx_favorites_user_created ON favorites (user_id, created_at DESC);
CREATE INDEX idx_favorites_recipe ON favorites (recipe_id);
