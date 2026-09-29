CREATE TABLE pos_terminals (
    id UUID PRIMARY KEY,
    agent_id UUID NOT NULL,
    terminal_id VARCHAR(30) NOT NULL UNIQUE,
    serial_number VARCHAR(80) NOT NULL UNIQUE,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_pos_terminals_agent FOREIGN KEY (agent_id) REFERENCES agents (id),
    CONSTRAINT chk_pos_terminals_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'BLOCKED'))
);

CREATE INDEX idx_pos_terminals_agent_id ON pos_terminals (agent_id);
CREATE INDEX idx_pos_terminals_status ON pos_terminals (status);
