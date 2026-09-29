CREATE TABLE agents (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE,
    agent_code VARCHAR(30) NOT NULL UNIQUE,
    business_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_agents_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_agents_status CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'DISABLED'))
);
