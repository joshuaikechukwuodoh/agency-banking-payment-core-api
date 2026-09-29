package com.portfolio.agencybanking.agent.repository;

import com.portfolio.agencybanking.agent.entity.Agent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AgentRepository extends JpaRepository<Agent, UUID> {

    Optional<Agent> findByAgentCode(String agentCode);

    Optional<Agent> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    boolean existsByAgentCode(String agentCode);
}
