package com.portfolio.agencybanking.wallet.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.entity.AccountType;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.entity.KycStatus;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.wallet.dto.WalletBalanceResponse;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private AccountRepository accountRepository;

    private WalletService walletService;

    @BeforeEach
    void setUp() {
        walletService = new WalletService(walletRepository, accountRepository);
    }

    @Test
    void createWalletCreatesZeroBalanceWalletForAccount() {
        Account account = account();

        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(walletRepository.existsByAccountId(account.getId())).thenReturn(false);
        when(walletRepository.save(any(Wallet.class))).thenAnswer(invocation -> {
            Wallet wallet = invocation.getArgument(0);
            wallet.setId(UUID.randomUUID());
            wallet.setVersion(0L);
            wallet.setCreatedAt(Instant.now());
            wallet.setUpdatedAt(wallet.getCreatedAt());
            return wallet;
        });

        WalletBalanceResponse response = walletService.createWalletForAccount(account.getId());

        ArgumentCaptor<Wallet> walletCaptor = ArgumentCaptor.forClass(Wallet.class);
        verify(walletRepository).save(walletCaptor.capture());
        Wallet savedWallet = walletCaptor.getValue();

        assertThat(savedWallet.getAccount()).isEqualTo(account);
        assertThat(savedWallet.getAvailableBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(savedWallet.getLedgerBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.availableBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.ledgerBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.version()).isZero();
    }

    @Test
    void createWalletRejectsDuplicateWalletForAccount() {
        Account account = account();

        when(accountRepository.findById(account.getId())).thenReturn(Optional.of(account));
        when(walletRepository.existsByAccountId(account.getId())).thenReturn(true);

        assertThatThrownBy(() -> walletService.createWalletForAccount(account.getId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Wallet already exists for this account");

        verify(walletRepository, never()).save(any(Wallet.class));
    }

    @Test
    void getWalletBalanceReturnsWalletById() {
        Wallet wallet = wallet(account());
        when(walletRepository.findById(wallet.getId())).thenReturn(Optional.of(wallet));

        WalletBalanceResponse response = walletService.getWalletBalance(wallet.getId());

        assertThat(response.id()).isEqualTo(wallet.getId());
        assertThat(response.accountNumber()).isEqualTo(wallet.getAccount().getAccountNumber());
        assertThat(response.availableBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void getWalletBalanceByAccountNumberReturnsWallet() {
        Wallet wallet = wallet(account());
        when(walletRepository.findByAccountAccountNumber(wallet.getAccount().getAccountNumber()))
                .thenReturn(Optional.of(wallet));

        WalletBalanceResponse response = walletService.getWalletBalanceByAccountNumber(
                wallet.getAccount().getAccountNumber()
        );

        assertThat(response.id()).isEqualTo(wallet.getId());
        assertThat(response.ledgerBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void ensureSufficientAvailableBalanceRejectsNegativeResult() {
        Wallet wallet = wallet(account());

        assertThatThrownBy(() -> walletService.ensureSufficientAvailableBalance(wallet, new BigDecimal("1000.01")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Insufficient available balance");
    }

    @Test
    void ensureSufficientAvailableBalanceAcceptsAffordableAmount() {
        Wallet wallet = wallet(account());

        walletService.ensureSufficientAvailableBalance(wallet, new BigDecimal("1000.00"));

        assertThat(wallet.getAvailableBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void walletUsesVersionFieldForOptimisticLocking() throws NoSuchFieldException {
        assertThat(Wallet.class.getDeclaredField("version").isAnnotationPresent(jakarta.persistence.Version.class))
                .isTrue();
    }

    private Account account() {
        Instant now = Instant.now();
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("john@example.com")
                .phoneNumber("08012345678")
                .passwordHash("hashed-password")
                .role(Role.CUSTOMER)
                .status(UserStatus.ACTIVE)
                .build();
        Customer customer = Customer.builder()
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

    private Wallet wallet(Account account) {
        Instant now = Instant.now();

        return Wallet.builder()
                .id(UUID.randomUUID())
                .account(account)
                .availableBalance(new BigDecimal("1000.00"))
                .ledgerBalance(new BigDecimal("1000.00"))
                .version(2L)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
