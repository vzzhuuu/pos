CREATE TABLE roles (
                       name        VARCHAR(50) PRIMARY KEY,
                       description VARCHAR(255)
);

CREATE TABLE role_permissions (
                                  role_name  VARCHAR(50) NOT NULL REFERENCES roles (name) ON DELETE CASCADE,
                                  permission VARCHAR(50) NOT NULL,
                                  PRIMARY KEY (role_name, permission)
);

-- The two roles every install starts with. ADMIN always gets every permission in code,
-- so it needs no rows here. CASHIER starts with none: the owner ticks what each role may do.
INSERT INTO roles (name, description) VALUES
                                          ('ADMIN', 'Full access'),
                                          ('CASHIER', 'Front counter: makes sales and looks things up');

-- Users must have a role that exists
ALTER TABLE users ADD CONSTRAINT fk_users_role FOREIGN KEY (role) REFERENCES roles (name);