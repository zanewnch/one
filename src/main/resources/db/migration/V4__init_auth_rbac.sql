CREATE SCHEMA IF NOT EXISTS auth;

CREATE TABLE auth.users (
    user_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username TEXT NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE auth.roles (
    role_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL
);

CREATE TABLE auth.permissions (
    permission_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL
);

CREATE TABLE auth.user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user
        FOREIGN KEY (user_id) REFERENCES auth.users(user_id),
    CONSTRAINT fk_user_roles_role
        FOREIGN KEY (role_id) REFERENCES auth.roles(role_id)
);

CREATE TABLE auth.role_permissions (
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_role_permissions_role
        FOREIGN KEY (role_id) REFERENCES auth.roles(role_id),
    CONSTRAINT fk_role_permissions_permission
        FOREIGN KEY (permission_id) REFERENCES auth.permissions(permission_id)
);

INSERT INTO auth.roles (code, name) VALUES ('USER', '一般使用者');
INSERT INTO auth.permissions (code, name) VALUES ('stock:read', '查詢股價');
INSERT INTO auth.users (username, password_hash)
VALUES ('dev', '{bcrypt}$2a$10$6P.6L.6xZSuqcTFw1K9EV.a5YP/PSc4tn6rRv2Fg6vYAohq0v3sca');

INSERT INTO auth.user_roles (user_id, role_id)
SELECT users.user_id, roles.role_id
FROM auth.users
JOIN auth.roles ON roles.code = 'USER'
WHERE users.username = 'dev';

INSERT INTO auth.role_permissions (role_id, permission_id)
SELECT roles.role_id, permissions.permission_id
FROM auth.roles
JOIN auth.permissions ON permissions.code = 'stock:read'
WHERE roles.code = 'USER';
