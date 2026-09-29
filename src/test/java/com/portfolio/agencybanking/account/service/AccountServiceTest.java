package com.portfolio.agencybanking.account.service;

import com.portfolio.agencybanking.account.dto.AccountResponse;
import com.portfolio.agencybanking.account.dto.CreateAccountRequest;
import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.entity.AccountType;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.entity.KycStatus;
import com.portfolio.agencybanking.customer.repository.CustomerRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditService auditService;

    private AccountService accountService;

    @BeforeEach
    void setUp() {
        accountService = new AccountService(accountRepository, customerRepository, userRepository, auditService);
    }

    @Test
    void createAccountCreatesActiveNgnAccountForCurrentCustomer() {
        User user = user(Role.CUSTOMER);
        Customer customer = customer(user);
        CreateAccountRequest request = new CreateAccountRequest(AccountType.SAVINGS, null);

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(customerRepository.findByUserId(user.getId())).thenReturn(Optional.of(customer));
        when(accountRepository.existsByCustomerIdAndAccountTypeAndCurrency(
                customer.getId(),
                AccountType.SAVINGS,
                "NGN"
        )).thenReturn(false);
        when(accountRepository.existsByAccountNumber(any(String.class))).thenReturn(false);
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            account.setId(UUID.randomUUID());
            account.setCreatedAt(Instant.now());
            account.setUpdatedAt(account.getCreatedAt());
            return account;
        });

        AccountResponse response = accountService.createAccount(user.getEmail(), request);

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        Account savedAccount = accountCaptor.getValue();

        assertThat(savedAccount.getCustomer()).isEqualTo(customer);
        assertThat(savedAccount.getAccountNumber()).isNotBlank();
        assertThat(savedAccount.getAccountType()).isEqualTo(AccountType.SAVINGS);
        assertThat(savedAccount.getCurrency()).isEqualTo("NGN");
        assertThat(savedAccount.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(response.accountNumber()).isEqualTo(savedAccount.getAccountNumber());
        assertThat(response.customerId()).isEqualTo(customer.getId());
        verify(auditService).record(
                user.getId(),
                "ACCOUNT_CREATED",
                "ACCOUNT",
                savedAccount.getId().toString(),
                "{\"accountNumber\":\"" + savedAccount.getAccountNumber()
                        + "\",\"accountType\":\"SAVINGS\",\"currency\":\"NGN\"}"
        );
    }

    @Test
    void createAccountRejectsDuplicateTypeAndCurrencyForCustomer() {
        User user = user(Role.CUSTOMER);
        Customer customer = customer(user);
        CreateAccountRequest request = new CreateAccountRequest(AccountType.SAVINGS, "ngn");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(customerRepository.findByUserId(user.getId())).thenReturn(Optional.of(customer));
        when(accountRepository.existsByCustomerIdAndAccountTypeAndCurrency(
                customer.getId(),
                AccountType.SAVINGS,
                "NGN"
        )).thenReturn(true);

        assertThatThrownBy(() -> accountService.createAccount(user.getEmail(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Customer already has this account type for the currency");

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void createAccountRejectsNonCustomerUser() {
        User user = user(Role.AGENT);
        CreateAccountRequest request = new CreateAccountRequest(AccountType.SAVINGS, "NGN");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> accountService.createAccount(user.getEmail(), request))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Only customer users can create accounts");

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void getAccountByIdReturnsAccount() {
        Account account = account(customer(user(Role.CUSTOMER)));
        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));

        AccountResponse response = accountService.getAccountById(account.getId());

        assertThat(response.id()).isEqualTo(account.getId());
        assertThat(response.accountNumber()).isEqualTo(account.getAccountNumber());
    }

    @Test
    void getAccountByAccountNumberReturnsAccount() {
        Account account = account(customer(user(Role.CUSTOMER)));
        when(accountRepository.findByAccountNumber(account.getAccountNumber())).thenReturn(Optional.of(account));

        AccountResponse response = accountService.getAccountByAccountNumber(account.getAccountNumber());

        assertThat(response.id()).isEqualTo(account.getId());
        assertThat(response.accountNumber()).isEqualTo(account.getAccountNumber());
    }

    @Test
    void getCurrentCustomerAccountsReturnsAccountsForAuthenticatedCustomer() {
        User user = user(Role.CUSTOMER);
        Customer customer = customer(user);
        Account account = account(customer);

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(customerRepository.findByUserId(user.getId())).thenReturn(Optional.of(customer));
        when(accountRepository.findByCustomerId(customer.getId())).thenReturn(List.of(account));

        List<AccountResponse> response = accountService.getCurrentCustomerAccounts(user.getEmail());

        assertThat(response).hasSize(1);
        assertThat(response.getFirst().accountNumber()).isEqualTo(account.getAccountNumber());
    }

    private User user(Role role) {
        return User.builder()
                .id(UUID.randomUUID())
                .email("john@example.com")
                .phoneNumber("08012345678")
                .passwordHash("hashed-password")
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
    }

    private Customer customer(User user) {
        Instant now = Instant.now();

        return Customer.builder()
                .id(UUID.randomUUID())
                .user(user)
                .customerNumber("CUS-ABC123DEF456")
                .firstName("John")
                .lastName("Doe")
                .phoneNumber("08012345678")
                .email(user.getEmail())
                .kycStatus(KycStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private Account account(Customer customer) {
        Instant now = Instant.now();

        return Account.builder()
                .id(UUID.randomUUID())
                .customer(customer)
                .accountNumber("100123456789")
                .accountType(AccountType.SAVINGS)
                .currency("NGN")
                .status(AccountStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
