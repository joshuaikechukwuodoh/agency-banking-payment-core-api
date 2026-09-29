package com.portfolio.agencybanking.integration.fineract.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.entity.AccountType;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.entity.KycStatus;
import com.portfolio.agencybanking.customer.repository.CustomerRepository;
import com.portfolio.agencybanking.integration.fineract.client.FineractClient;
import com.portfolio.agencybanking.integration.fineract.client.FineractIntegrationException;
import com.portfolio.agencybanking.integration.fineract.config.FineractConfig.FineractProperties;
import com.portfolio.agencybanking.integration.fineract.dto.FineractAccountRequest;
import com.portfolio.agencybanking.integration.fineract.dto.FineractAccountResponse;
import com.portfolio.agencybanking.integration.fineract.dto.FineractCustomerRequest;
import com.portfolio.agencybanking.integration.fineract.dto.FineractCustomerResponse;
import com.portfolio.agencybanking.integration.fineract.dto.FineractTransactionResponse;
import com.portfolio.agencybanking.ledger.repository.LedgerEntryRepository;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FineractIntegrationServiceTest {

    @Mock
    private FineractClient fineractClient;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private AuditService auditService;

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @Mock
    private TransactionRepository transactionRepository;

    private FineractCustomerService customerService;
    private FineractAccountService accountService;
    private FineractTransactionService transactionService;

    @BeforeEach
    void setUp() {
        customerService = new FineractCustomerService(fineractClient, customerRepository, auditService);
        accountService = new FineractAccountService(fineractClient, accountRepository, auditService);
        transactionService = new FineractTransactionService(fineractClient, accountRepository, auditService);
        lenient().when(fineractClient.properties()).thenReturn(properties());
    }

    @Test
    void customerRequestMapping() {
        FineractCustomerRequest request = customerService.toRequest(customer(null));

        assertThat(request.officeId()).isEqualTo(3L);
        assertThat(request.firstname()).isEqualTo("Ada");
        assertThat(request.lastname()).isEqualTo("Lovelace");
        assertThat(request.externalId()).startsWith("CUS-");
        assertThat(request.locale()).isEqualTo("en");
    }

    @Test
    void accountRequestMapping() {
        Account account = account(101L, null);

        FineractAccountRequest request = accountService.toRequest(account);

        assertThat(request.clientId()).isEqualTo(101L);
        assertThat(request.productId()).isEqualTo(8L);
        assertThat(request.externalId()).isEqualTo(account.getAccountNumber());
    }

    @Test
    void returnedExternalIdsAreStored() {
        Customer customer = customer(null);
        when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
        when(fineractClient.post(eq("/clients"), any(FineractCustomerRequest.class), eq(FineractCustomerResponse.class)))
                .thenReturn(new FineractCustomerResponse(null, 55L, null, null));

        FineractCustomerResponse response = customerService.createCustomer(customer.getId());

        assertThat(response.externalId()).isEqualTo(55L);
        assertThat(customer.getFineractCustomerId()).isEqualTo(55L);
        verify(customerRepository).save(customer);
    }

    @Test
    void auditLoggingForCustomerCreated() {
        Customer customer = customer(null);
        when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
        when(fineractClient.post(eq("/clients"), any(FineractCustomerRequest.class), eq(FineractCustomerResponse.class)))
                .thenReturn(new FineractCustomerResponse(55L, null, null, null));

        customerService.createCustomer(customer.getId());

        verify(auditService).record(
                customer.getUser().getId(),
                "FINERACT_CUSTOMER_CREATED",
                "CUSTOMER",
                customer.getId().toString(),
                "{\"fineractCustomerId\":55}"
        );
    }

    @Test
    void localDomainRemainsConsistentWhenFineractCallFails() {
        Customer customer = customer(null);
        when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
        when(fineractClient.post(eq("/clients"), any(FineractCustomerRequest.class), eq(FineractCustomerResponse.class)))
                .thenThrow(new FineractIntegrationException("Fineract rejected the request"));

        assertThatThrownBy(() -> customerService.createCustomer(customer.getId()))
                .isInstanceOf(FineractIntegrationException.class)
                .hasMessage("Fineract rejected the request");

        assertThat(customer.getFineractCustomerId()).isNull();
        verify(customerRepository, never()).save(any(Customer.class));
        verify(auditService).record(customer.getUser().getId(), "FINERACT_REQUEST_FAILED", "CUSTOMER", customer.getId().toString(), "{\"operation\":\"CREATE_CUSTOMER\"}");
    }

    @Test
    void accountExternalIdStoredAndAudited() {
        Account account = account(101L, null);
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(fineractClient.post(eq("/savingsaccounts"), any(FineractAccountRequest.class), eq(FineractAccountResponse.class)))
                .thenReturn(new FineractAccountResponse(null, 77L, null));

        FineractAccountResponse response = accountService.createAccount(account.getId());

        assertThat(response.externalId()).isEqualTo(77L);
        assertThat(account.getFineractAccountId()).isEqualTo(77L);
        verify(accountRepository).save(account);
        verify(auditService).record(account.getCustomer().getUser().getId(), "FINERACT_ACCOUNT_CREATED", "ACCOUNT", account.getId().toString(), "{\"fineractAccountId\":77}");
    }

    @Test
    void fineractTransactionDoesNotMoveLocalWalletLedgerOrTransaction() {
        Account account = account(101L, 77L);
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(fineractClient.post(eq("/savingsaccounts/77/transactions?command=deposit"), any(), eq(FineractTransactionResponse.class)))
                .thenReturn(new FineractTransactionResponse(900L, null, null));

        transactionService.postDeposit(account.getId(), new BigDecimal("100.00"), "Sandbox deposit");

        verifyNoInteractions(walletRepository);
        verifyNoInteractions(ledgerEntryRepository);
        verifyNoInteractions(transactionRepository);
        verify(auditService).record(account.getCustomer().getUser().getId(), "FINERACT_TRANSACTION_POSTED", "ACCOUNT", account.getId().toString(), "{\"command\":\"deposit\",\"fineractTransactionId\":900}");
    }

    private FineractProperties properties() {
        return new FineractProperties(
                "http://localhost:8443/fineract-provider/api/v1",
                "user",
                "password",
                "default",
                3L,
                8L
        );
    }

    private Customer customer(Long fineractCustomerId) {
        Instant now = Instant.now();
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("ada@example.com")
                .phoneNumber("08012345678")
                .passwordHash("hash")
                .role(Role.CUSTOMER)
                .status(UserStatus.ACTIVE)
                .build();
        return Customer.builder()
                .id(UUID.randomUUID())
                .user(user)
                .customerNumber("CUS-" + UUID.randomUUID().toString().substring(0, 8))
                .firstName("Ada")
                .lastName("Lovelace")
                .phoneNumber("08012345678")
                .email("ada@example.com")
                .fineractCustomerId(fineractCustomerId)
                .kycStatus(KycStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private Account account(Long fineractCustomerId, Long fineractAccountId) {
        Instant now = Instant.now();
        return Account.builder()
                .id(UUID.randomUUID())
                .customer(customer(fineractCustomerId))
                .accountNumber("100000000001")
                .accountType(AccountType.SAVINGS)
                .currency("NGN")
                .fineractAccountId(fineractAccountId)
                .status(AccountStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
