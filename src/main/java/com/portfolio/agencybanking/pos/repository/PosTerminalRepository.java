package com.portfolio.agencybanking.pos.repository;

import com.portfolio.agencybanking.pos.entity.PosTerminal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PosTerminalRepository extends JpaRepository<PosTerminal, UUID> {

    Optional<PosTerminal> findByTerminalId(String terminalId);

    List<PosTerminal> findByAgentIdOrderByCreatedAtDesc(UUID agentId);

    boolean existsByTerminalId(String terminalId);

    boolean existsBySerialNumber(String serialNumber);
}
