package com.portfolio.agencybanking.integration;

import com.portfolio.agencybanking.account.dto.AccountResponse;
import com.portfolio.agencybanking.account.dto.CreateAccountRequest;
import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.entity.AccountType;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.account.service.AccountService;
import com.portfolio.agencybanking.agent.dto.AgentResponse;
import com.portfolio.agencybanking.agent.dto.CreateAgentRequest;
import com.portfolio.agencybanking.agent.service.AgentService;
import com.portfolio.agencybanking.auth.dto.AuthResponse;
import com.portfolio.agencybanking.auth.dto.LoginRequest;
import com.portfolio.agencybanking.auth.dto.RegisterRequest;
import com.portfolio.agencybanking.auth.service.AuthService;
import com.portfolio.agencybanking.audit.entity.AuditLog;
import com.portfolio.agencybanking.audit.repository.AuditLogRepository;
import com.portfolio.agencybanking.common.security.JwtService;
import com.portfolio.agencybanking.customer.dto.CreateCustomerRequest;
import com.portfolio.agencybanking.customer.dto.CustomerResponse;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.entity.KycStatus;
import com.portfolio.agencybanking.customer.repository.CustomerRepository;
import com.portfolio.agencybanking.customer.service.CustomerService;
import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import com.portfolio.agencybanking.iso8583.service.Iso8583Service;
import com.portfolio.agencybanking.ledger.entity.LedgerEntry;
import com.portfolio.agencybanking.ledger.entity.LedgerEntryType;
import com.portfolio.agencybanking.ledger.repository.LedgerEntryRepository;
import com.portfolio.agencybanking.payment.dto.InitiatePaymentRequest;
import com.portfolio.agencybanking.payment.dto.PaymentResponse;
import com.portfolio.agencybanking.payment.entity.PaymentRequest;
import com.portfolio.agencybanking.payment.entity.PaymentStatus;
import com.portfolio.agencybanking.payment.repository.PaymentRepository;
import com.portfolio.agencybanking.payment.service.PaymentService;
import com.portfolio.agencybanking.pos.dto.CreatePosTerminalRequest;
import com.portfolio.agencybanking.pos.dto.PosTerminalResponse;
import com.portfolio.agencybanking.pos.entity.PosTerminalStatus;
import com.portfolio.agencybanking.pos.service.PosTerminalService;
import com.portfolio.agencybanking.reconciliation.dto.ExternalTransactionRecord;
import com.portfolio.agencybanking.reconciliation.dto.ReconciliationSummaryResponse;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationEntry;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationStatus;
import com.portfolio.agencybanking.reconciliation.repository.ReconciliationEntryRepository;
import com.portfolio.agencybanking.reconciliation.service.ReconciliationService;
import com.portfolio.agencybanking.reversal.dto.ReversalResponse;
import com.portfolio.agencybanking.reversal.entity.ReversalStatus;
import com.portfolio.agencybanking.reversal.service.ReversalService;
import com.portfolio.agencybanking.settlement.dto.SettlementSummaryResponse;
import com.portfolio.agencybanking.settlement.entity.SettlementStatus;
import com.portfolio.agencybanking.settlement.repository.SettlementEntryRepository;
import com.portfolio.agencybanking.settlement.service.SettlementService;
import com.portfolio.agencybanking.switching.adapter.PaymentSwitch;
import com.portfolio.agencybanking.switching.simulator.SimulationScenario;
import com.portfolio.agencybanking.switching.simulator.SwitchSimulationConfig;
import com.portfolio.agencybanking.transaction.dto.DepositRequest;
import com.portfolio.agencybanking.transaction.dto.TransactionResponse;
import com.portfolio.agencybanking.transaction.dto.TransferRequest;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.entity.TransactionType;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import com.portfolio.agencybanking.transaction.service.TransactionService;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.user.repository.UserRepository;
import com.portfolio.agencybanking.wallet.dto.WalletBalanceResponse;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import com.portfolio.agencybanking.wallet.service.WalletService;
import com.portfolio.agencybanking.webhook.entity.WebhookProcessingStatus;
import com.portfolio.agencybanking.webhook.service.WebhookResult;
import com.portfolio.agencybanking.webhook.service.WebhookService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AgencyBankingEndToEndIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private CustomerService customerService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private AgentService agentService;

    @Autowired
    private PosTerminalService posTerminalService;

    @Autowired
    private Iso8583Service iso8583Service;

    @Autowired
    private PaymentSwitch paymentSwitch;

    @Autowired
    private SwitchSimulationConfig switchSimulationConfig;

    @Autowired
    private ReversalService reversalService;

    @Autowired
    private ReconciliationService reconciliationService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private WebhookService webhookService;

    @Autowired
    private SettlementService settlementService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ReconciliationEntryRepository reconciliationEntryRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private SettlementEntryRepository settlementEntryRepository;

    @BeforeEach
    void setUp() {
        ensureClearingAccount();
        switchSimulationConfig.setScenario(SimulationScenario.APPROVED);
    }

    @Test
    void customerOnboardingCreatesRelatedCustomerAccountAndWallet() {
        CustomerFixture customer = onboardCustomer();

        AuthResponse login = authService.login(new LoginRequest(customer.email, "Password123!"));
        WalletBalanceResponse walletBalance = walletService.getWalletBalanceByAccountNumber(customer.account.getAccountNumber());
        AccountResponse retrievedAccount = accountService.getAccountById(customer.account.getId());

        assertThat(jwtService.isTokenValid(login.accessToken(), customer.email)).isTrue();
        assertThat(customer.customer.getEmail()).isEqualTo(customer.email);
        assertThat(customer.account.getCustomer().getId()).isEqualTo(customer.customer.getId());
        assertThat(customer.wallet.getAccount().getId()).isEqualTo(customer.account.getId());
        assertThat(retrievedAccount.customerId()).isEqualTo(customer.customer.getId());
        assertThat(walletBalance.availableBalance()).isEqualByComparingTo("0.00");
        assertThat(walletBalance.ledgerBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void depositCreatesSuccessfulTransactionBalancedLedgerAuditAndWalletChange() {
        CustomerFixture customer = onboardCustomer();

        TransactionResponse deposit = deposit(customer, "50000.00", "deposit-flow");

        Wallet wallet = wallet(customer.account);
        List<LedgerEntry> entries = ledgerEntryRepository.findByTransactionId(deposit.id());
        List<AuditLog> audits = auditLogRepository.findByResourceTypeAndResourceIdOrderByCreatedAtDesc("TRANSACTION", deposit.id().toString());

        assertThat(deposit.status()).isEqualTo(TransactionStatus.SUCCESSFUL);
        assertThat(wallet.getAvailableBalance()).isEqualByComparingTo("50000.00");
        assertThat(wallet.getLedgerBalance()).isEqualByComparingTo("50000.00");
        assertBalanced(entries);
        assertThat(audits).extracting(AuditLog::getAction).contains("DEPOSIT_COMPLETED");
    }

    @Test
    void transferMovesMoneyOnceAndCreatesBalancedLedgerAndAudit() {
        CustomerFixture source = onboardCustomer();
        CustomerFixture destination = onboardCustomer();
        deposit(source, "50000.00", "fund-transfer-source");

        TransactionResponse transfer = transfer(source, destination, "10000.00", "transfer-flow");

        assertThat(transfer.reference()).isNotBlank();
        assertThat(transfer.status()).isEqualTo(TransactionStatus.SUCCESSFUL);
        assertThat(wallet(source.account).getAvailableBalance()).isEqualByComparingTo("40000.00");
        assertThat(wallet(destination.account).getAvailableBalance()).isEqualByComparingTo("10000.00");
        assertBalanced(ledgerEntryRepository.findByTransactionId(transfer.id()));
        assertThat(auditLogRepository.findByResourceTypeAndResourceIdOrderByCreatedAtDesc("TRANSACTION", transfer.id().toString()))
                .extracting(AuditLog::getAction)
                .contains("TRANSFER_COMPLETED");
    }

    @Test
    void insufficientFundsTransferRollsBackWithoutPartialFinancialState() {
        CustomerFixture source = onboardCustomer();
        CustomerFixture destination = onboardCustomer();
        deposit(source, "1000.00", "small-funding");
        long ledgerCountBefore = ledgerEntryRepository.count();

        assertThatThrownBy(() -> transfer(source, destination, "10000.00", "insufficient-transfer"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Insufficient balance");

        assertThat(wallet(source.account).getAvailableBalance()).isEqualByComparingTo("1000.00");
        assertThat(wallet(destination.account).getAvailableBalance()).isEqualByComparingTo("0.00");
        assertThat(ledgerEntryRepository.count()).isEqualTo(ledgerCountBefore);
        assertThat(transactionRepository.findByIdempotencyKey("insufficient-transfer-" + source.unique)).isEmpty();
    }

    @Test
    void repeatedTransferIdempotencyKeyMovesMoneyOnlyOnce() {
        CustomerFixture source = onboardCustomer();
        CustomerFixture destination = onboardCustomer();
        deposit(source, "50000.00", "fund-idempotency-source");
        TransferRequest request = transferRequest(source, destination, "10000.00", "same-transfer-key");

        TransactionResponse first = transactionService.transfer(source.email, request);
        TransactionResponse duplicate = transactionService.transfer(source.email, request);

        assertThat(duplicate.id()).isEqualTo(first.id());
        assertThat(duplicate.reference()).isEqualTo(first.reference());
        assertThat(wallet(source.account).getAvailableBalance()).isEqualByComparingTo("40000.00");
        assertThat(wallet(destination.account).getAvailableBalance()).isEqualByComparingTo("10000.00");
        assertThat(ledgerEntryRepository.findByTransactionId(first.id())).hasSize(2);
    }

    @Test
    void concurrentTransfersAgainstSameWalletDoNotOverdraw() throws Exception {
        CustomerFixture source = onboardCustomer();
        CustomerFixture firstDestination = onboardCustomer();
        CustomerFixture secondDestination = onboardCustomer();
        deposit(source, "10000.00", "fund-concurrent-source");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(2);

        Callable<TransferAttempt> firstTransfer = () -> concurrentTransfer(start, source, firstDestination, "concurrent-one");
        Callable<TransferAttempt> secondTransfer = () -> concurrentTransfer(start, source, secondDestination, "concurrent-two");
        Future<TransferAttempt> firstFuture = executorService.submit(firstTransfer);
        Future<TransferAttempt> secondFuture = executorService.submit(secondTransfer);

        start.countDown();
        TransferAttempt firstAttempt = firstFuture.get(10, TimeUnit.SECONDS);
        TransferAttempt secondAttempt = secondFuture.get(10, TimeUnit.SECONDS);
        executorService.shutdownNow();

        List<TransferAttempt> attempts = List.of(firstAttempt, secondAttempt);
        List<TransferAttempt> successfulAttempts = attempts.stream()
                .filter(TransferAttempt::successful)
                .toList();
        BigDecimal combinedDestinationBalance = wallet(firstDestination.account).getAvailableBalance()
                .add(wallet(secondDestination.account).getAvailableBalance());

        assertThat(successfulAttempts).hasSize(1);
        assertThat(attempts).filteredOn(attempt -> !attempt.successful()).hasSize(1);
        assertThat(wallet(source.account).getAvailableBalance()).isEqualByComparingTo("2000.00");
        assertThat(combinedDestinationBalance).isEqualByComparingTo("8000.00");
        assertBalanced(ledgerEntryRepository.findByTransactionId(successfulAttempts.getFirst().response().id()));
    }

    @Test
    void posTerminalLifecycleValidatesBlockedTerminalCannotBeUsed() {
        AgentFixture agent = onboardAgent();

        PosTerminalResponse terminal = posTerminalService.createTerminal(
                agent.email,
                new CreatePosTerminalRequest("SN-" + agent.unique)
        );

        assertThat(terminal.status()).isEqualTo(PosTerminalStatus.ACTIVE);
        assertThat(posTerminalService.validateActiveTerminal(terminal.terminalId()).getTerminalId())
                .isEqualTo(terminal.terminalId());

        PosTerminalResponse blockedTerminal = posTerminalService.blockTerminal(terminal.terminalId());

        assertThat(blockedTerminal.status()).isEqualTo(PosTerminalStatus.BLOCKED);
        assertThatThrownBy(() -> posTerminalService.validateActiveTerminal(terminal.terminalId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("POS terminal is blocked");
    }

    @Test
    void iso8583RequestsFlowThroughSwitchSimulatorScenarios() {
        Iso8583Request request = iso8583Service.buildFinancialRequest(
                new BigDecimal("10000.00"),
                "POS-12345678",
                "MERCHANT-001",
                "NGN"
        );

        assertThat(request.stan()).hasSize(6);
        assertThat(request.rrn()).hasSize(16);

        assertSwitchScenario(request, SimulationScenario.APPROVED, "00", "APPROVED");
        assertSwitchScenario(request, SimulationScenario.INSUFFICIENT_FUNDS, "51", "INSUFFICIENT_FUNDS");
        assertSwitchScenario(request, SimulationScenario.SWITCH_UNAVAILABLE, "91", "ISSUER_OR_SWITCH_INOPERATIVE");
        assertSwitchScenario(request, SimulationScenario.SYSTEM_ERROR, "96", "SYSTEM_MALFUNCTION");
    }

    @Test
    void reversalRestoresBalancesCreatesReverseLedgerAndIsIdempotent() {
        CustomerFixture customer = onboardCustomer();
        TransactionResponse deposit = deposit(customer, "50000.00", "deposit-for-reversal");
        List<LedgerEntry> originalEntries = ledgerEntryRepository.findByTransactionId(deposit.id());

        ReversalResponse reversal = reversalService.reverseTransaction(deposit.id(), "Customer dispute");
        ReversalResponse duplicate = reversalService.reverseTransaction(deposit.id(), "Duplicate request");

        Transaction originalTransaction = transactionRepository.findById(deposit.id()).orElseThrow();
        List<LedgerEntry> allEntries = ledgerEntryRepository.findByTransactionId(deposit.id());

        assertThat(reversal.status()).isEqualTo(ReversalStatus.SUCCESSFUL);
        assertThat(duplicate.reversalReference()).isEqualTo(reversal.reversalReference());
        assertThat(originalTransaction.getStatus()).isEqualTo(TransactionStatus.REVERSED);
        assertThat(wallet(customer.account).getAvailableBalance()).isEqualByComparingTo("0.00");
        assertThat(allEntries).hasSize(4);
        assertThat(originalEntries).extracting(LedgerEntry::getEntryType)
                .containsExactly(LedgerEntryType.DEBIT, LedgerEntryType.CREDIT);
        assertBalanced(allEntries);
        assertThat(auditLogRepository.findByResourceTypeAndResourceIdOrderByCreatedAtDesc("REVERSAL", reversal.reversalReference()))
                .extracting(AuditLog::getAction)
                .contains("REVERSAL_COMPLETED");
    }

    @Test
    void reconciliationDetectsAllStatusesWithoutMovingMoney() {
        CustomerFixture matched = onboardCustomer();
        CustomerFixture amountMismatch = onboardCustomer();
        CustomerFixture statusMismatch = onboardCustomer();
        CustomerFixture missingExternal = onboardCustomer();
        Instant start = Instant.now();
        TransactionResponse matchedDeposit = deposit(matched, "1000.00", "recon-match");
        TransactionResponse amountDeposit = deposit(amountMismatch, "2000.00", "recon-amount");
        TransactionResponse statusDeposit = deposit(statusMismatch, "3000.00", "recon-status");
        TransactionResponse missingExternalDeposit = deposit(missingExternal, "4000.00", "recon-missing-external");
        Instant end = Instant.now().plusSeconds(1);
        BigDecimal matchedBalanceBefore = wallet(matched.account).getAvailableBalance();
        long ledgerCountBefore = ledgerEntryRepository.count();

        ReconciliationSummaryResponse summary = reconciliationService.reconcile(start, end, List.of(
                external(matchedDeposit.reference(), "1000.00", "SUCCESSFUL"),
                external(amountDeposit.reference(), "2500.00", "SUCCESSFUL"),
                external(statusDeposit.reference(), "3000.00", "FAILED"),
                external("EXT-ONLY-" + UUID.randomUUID(), "5000.00", "SUCCESSFUL")
        ));
        List<ReconciliationEntry> entries = reconciliationEntryRepository.findByRunId(summary.id());

        assertThat(entries).extracting(ReconciliationEntry::getStatus)
                .contains(
                        ReconciliationStatus.MATCHED,
                        ReconciliationStatus.MISMATCHED,
                        ReconciliationStatus.MISSING_INTERNAL,
                        ReconciliationStatus.MISSING_EXTERNAL
                );
        assertThat(entries.stream()
                .filter(entry -> missingExternalDeposit.reference().equals(entry.getInternalReference()))
                .findFirst())
                .get()
                .extracting(ReconciliationEntry::getStatus)
                .isEqualTo(ReconciliationStatus.MISSING_EXTERNAL);
        assertThat(wallet(matched.account).getAvailableBalance()).isEqualByComparingTo(matchedBalanceBefore);
        assertThat(ledgerEntryRepository.count()).isEqualTo(ledgerCountBefore);
    }

    @Test
    void paymentInitiationAndWebhookIdempotencyProtectTerminalState() {
        CustomerFixture customer = onboardCustomer();
        long ledgerCountBefore = ledgerEntryRepository.count();

        PaymentResponse payment = paymentService.initiatePayment(
                customer.email,
                new InitiatePaymentRequest(
                        "payment-" + customer.unique,
                        "SIMULATOR",
                        new BigDecimal("1000.00"),
                        "NGN",
                        "Integration payment"
                )
        );
        PaymentResponse duplicate = paymentService.initiatePayment(
                customer.email,
                new InitiatePaymentRequest(
                        "payment-" + customer.unique,
                        "SIMULATOR",
                        new BigDecimal("1000.00"),
                        "NGN",
                        "Integration payment"
                )
        );
        PaymentRequest savedPayment = paymentRepository.findByProviderReference(payment.providerReference()).orElseThrow();

        WebhookResult webhook = webhookService.processPaymentWebhook(
                signature("evt-" + customer.unique),
                webhookPayload("evt-" + customer.unique, payment.providerReference(), "SUCCESSFUL")
        );
        WebhookResult duplicateWebhook = webhookService.processPaymentWebhook(
                signature("evt-" + customer.unique),
                webhookPayload("evt-" + customer.unique, payment.providerReference(), "SUCCESSFUL")
        );
        webhookService.processPaymentWebhook(
                signature("evt-old-" + customer.unique),
                webhookPayload("evt-old-" + customer.unique, payment.providerReference(), "FAILED")
        );
        PaymentRequest afterOldWebhook = paymentRepository.findByProviderReference(payment.providerReference()).orElseThrow();

        assertThat(payment.status()).isEqualTo(PaymentStatus.SUCCESSFUL);
        assertThat(duplicate.id()).isEqualTo(payment.id());
        assertThat(savedPayment.getStatus()).isEqualTo(PaymentStatus.SUCCESSFUL);
        assertThat(webhook.status()).isEqualTo(WebhookProcessingStatus.PROCESSED);
        assertThat(duplicateWebhook.status()).isEqualTo(WebhookProcessingStatus.IGNORED);
        assertThat(afterOldWebhook.getStatus()).isEqualTo(PaymentStatus.SUCCESSFUL);
        assertThat(ledgerEntryRepository.count()).isEqualTo(ledgerCountBefore);
    }

    @Test
    void settlementIncludesEligibleTransactionsCalculatesTotalsAndPreventsDuplicates() {
        CustomerFixture successfulCustomer = onboardCustomer();
        CustomerFixture reversedCustomer = onboardCustomer();
        Instant start = Instant.now();
        TransactionResponse successful = deposit(successfulCustomer, "10000.00", "settlement-success");
        TransactionResponse reversed = deposit(reversedCustomer, "20000.00", "settlement-reversed");
        reversalService.reverseTransaction(reversed.id(), "Exclude reversed transaction");
        Transaction failed = failedTransaction(successfulCustomer);
        Instant end = Instant.now().plusSeconds(1);

        SettlementSummaryResponse firstBatch = settlementService.createSettlementBatch(
                LocalDate.now(),
                start,
                end
        );
        SettlementSummaryResponse secondBatch = settlementService.createSettlementBatch(
                LocalDate.now(),
                start,
                end
        );

        assertThat(firstBatch.status()).isEqualTo(SettlementStatus.COMPLETED);
        assertThat(firstBatch.transactionCount()).isEqualTo(1);
        assertThat(firstBatch.grossAmount()).isEqualByComparingTo("10000.00");
        assertThat(firstBatch.feesAmount()).isEqualByComparingTo("100.00");
        assertThat(firstBatch.netAmount()).isEqualByComparingTo("9900.00");
        assertThat(settlementEntryRepository.existsByTransactionId(successful.id())).isTrue();
        assertThat(settlementEntryRepository.existsByTransactionId(reversed.id())).isFalse();
        assertThat(settlementEntryRepository.existsByTransactionId(failed.getId())).isFalse();
        assertThat(secondBatch.transactionCount()).isZero();
    }

    private void assertSwitchScenario(
            Iso8583Request request,
            SimulationScenario scenario,
            String responseCode,
            String responseMessage
    ) {
        switchSimulationConfig.setScenario(scenario);
        Iso8583Response response = paymentSwitch.sendFinancialRequest(request);

        assertThat(response.mti()).isEqualTo(Iso8583Service.FINANCIAL_RESPONSE_MTI);
        assertThat(response.stan()).isEqualTo(request.stan());
        assertThat(response.rrn()).isEqualTo(request.rrn());
        assertThat(response.responseCode()).isEqualTo(responseCode);
        assertThat(response.responseMessage()).isEqualTo(responseMessage);
    }

    private CustomerFixture onboardCustomer() {
        String unique = unique();
        String email = "customer-" + unique + "@example.com";
        authService.register(new RegisterRequest(email, phone(unique), "Password123!", Role.CUSTOMER));
        CustomerResponse customerResponse = customerService.createCustomerProfile(
                email,
                new CreateCustomerRequest("Customer", "User", phone(unique))
        );
        AccountResponse accountResponse = accountService.createAccount(
                email,
                new CreateAccountRequest(AccountType.SAVINGS, "NGN")
        );
        WalletBalanceResponse walletResponse = walletService.createWalletForAccount(accountResponse.id());

        return new CustomerFixture(
                unique,
                email,
                userRepository.findByEmail(email).orElseThrow().getId(),
                customerRepository.findById(customerResponse.id()).orElseThrow(),
                accountRepository.findById(accountResponse.id()).orElseThrow(),
                walletRepository.findById(walletResponse.id()).orElseThrow()
        );
    }

    private AgentFixture onboardAgent() {
        String unique = unique();
        String email = "agent-" + unique + "@example.com";
        authService.register(new RegisterRequest(email, phone(unique), "Password123!", Role.AGENT));
        AgentResponse agentResponse = agentService.createAgentProfile(
                email,
                new CreateAgentRequest("Agent Business " + unique, phone(unique))
        );
        return new AgentFixture(unique, email, agentResponse);
    }

    private TransactionResponse deposit(CustomerFixture customer, String amount, String keyPrefix) {
        return transactionService.deposit(
                customer.email,
                new DepositRequest(
                        customer.account.getAccountNumber(),
                        new BigDecimal(amount),
                        "NGN",
                        "Integration deposit",
                        keyPrefix + "-" + customer.unique
                )
        );
    }

    private TransactionResponse transfer(CustomerFixture source, CustomerFixture destination, String amount, String keyPrefix) {
        return transactionService.transfer(source.email, transferRequest(source, destination, amount, keyPrefix));
    }

    private TransferAttempt concurrentTransfer(
            CountDownLatch start,
            CustomerFixture source,
            CustomerFixture destination,
            String keyPrefix
    ) throws InterruptedException {
        start.await();
        try {
            return new TransferAttempt(transfer(source, destination, "8000.00", keyPrefix), null);
        } catch (RuntimeException exception) {
            return new TransferAttempt(null, exception);
        }
    }

    private TransferRequest transferRequest(
            CustomerFixture source,
            CustomerFixture destination,
            String amount,
            String keyPrefix
    ) {
        return new TransferRequest(
                source.account.getAccountNumber(),
                destination.account.getAccountNumber(),
                new BigDecimal(amount),
                "NGN",
                "Integration transfer",
                keyPrefix + "-" + source.unique
        );
    }

    private Wallet wallet(Account account) {
        return walletRepository.findByAccountId(account.getId()).orElseThrow();
    }

    private void assertBalanced(List<LedgerEntry> entries) {
        BigDecimal totalDebit = entries.stream()
                .filter(entry -> entry.getEntryType() == LedgerEntryType.DEBIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCredit = entries.stream()
                .filter(entry -> entry.getEntryType() == LedgerEntryType.CREDIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertThat(entries).isNotEmpty();
        assertThat(totalDebit).isEqualByComparingTo(totalCredit);
    }

    private ExternalTransactionRecord external(String reference, String amount, String status) {
        return new ExternalTransactionRecord(
                reference,
                new BigDecimal(amount),
                status,
                "123456",
                "092912345678",
                "TERM-001"
        );
    }

    private Map<String, Object> webhookPayload(String eventId, String providerReference, String status) {
        return Map.of(
                "provider", "SIMULATOR",
                "eventId", eventId,
                "eventType", "payment.status",
                "providerReference", providerReference,
                "status", status
        );
    }

    private String signature(String eventId) {
        return "test-webhook-secret:SIMULATOR:" + eventId;
    }

    private Transaction failedTransaction(CustomerFixture customer) {
        return transactionRepository.save(Transaction.builder()
                .reference("TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase())
                .idempotencyKey("failed-" + UUID.randomUUID())
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.FAILED)
                .sourceAccount(customer.account)
                .destinationAccount(customer.account)
                .amount(new BigDecimal("30000.00"))
                .currency("NGN")
                .description("Failed transaction for settlement exclusion")
                .initiatedByUserId(customer.userId)
                .failureReason("Simulated failed transaction")
                .completedAt(Instant.now())
                .build());
    }

    private void ensureClearingAccount() {
        if (accountRepository.findByAccountNumber("999999999999").isPresent()) {
            return;
        }

        String unique = unique();
        User user = userRepository.save(User.builder()
                .email("clearing-" + unique + "@example.com")
                .phoneNumber(phone(unique))
                .passwordHash("not-used")
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        Customer customer = customerRepository.save(Customer.builder()
                .user(user)
                .customerNumber("CUS-CLEAR-" + unique.substring(0, 8).toUpperCase())
                .firstName("Clearing")
                .lastName("Account")
                .phoneNumber(phone(unique))
                .email(user.getEmail())
                .kycStatus(KycStatus.PENDING)
                .build());
        accountRepository.save(Account.builder()
                .customer(customer)
                .accountNumber("999999999999")
                .accountType(AccountType.SAVINGS)
                .currency("NGN")
                .status(AccountStatus.ACTIVE)
                .build());
    }

    private String unique() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private String phone(String unique) {
        String digits = unique.replaceAll("[^0-9]", "");
        String padded = (digits + "123456789012345").substring(0, 10);
        return "080" + padded;
    }

    private record CustomerFixture(
            String unique,
            String email,
            UUID userId,
            Customer customer,
            Account account,
            Wallet wallet
    ) {
    }

    private record AgentFixture(
            String unique,
            String email,
            AgentResponse agent
    ) {
    }

    private record TransferAttempt(TransactionResponse response, RuntimeException exception) {

        private boolean successful() {
            return response != null && exception == null;
        }
    }
}
