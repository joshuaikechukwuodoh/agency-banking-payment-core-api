package com.portfolio.agencybanking.customer.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.customer.dto.CreateCustomerRequest;
import com.portfolio.agencybanking.customer.dto.CustomerResponse;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditService auditService;

    private CustomerService customerService;

    @BeforeEach
    void setUp() {
        customerService = new CustomerService(customerRepository, userRepository, auditService);
    }

    @Test
    void createCustomerProfileCreatesPendingProfileForCustomerUser() {
        User user = user(Role.CUSTOMER);
        CreateCustomerRequest request = new CreateCustomerRequest(" John ", " Doe ", "08012345678");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(customerRepository.existsByUserId(user.getId())).thenReturn(false);
        when(customerRepository.existsByCustomerNumber(any(String.class))).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            customer.setId(UUID.randomUUID());
            customer.setCreatedAt(Instant.now());
            customer.setUpdatedAt(customer.getCreatedAt());
            return customer;
        });

        CustomerResponse response = customerService.createCustomerProfile(user.getEmail(), request);

        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerRepository).save(customerCaptor.capture());
        Customer savedCustomer = customerCaptor.getValue();

        assertThat(savedCustomer.getUser()).isEqualTo(user);
        assertThat(savedCustomer.getFirstName()).isEqualTo("John");
        assertThat(savedCustomer.getLastName()).isEqualTo("Doe");
        assertThat(savedCustomer.getPhoneNumber()).isEqualTo("08012345678");
        assertThat(savedCustomer.getEmail()).isEqualTo(user.getEmail());
        assertThat(savedCustomer.getKycStatus()).isEqualTo(KycStatus.PENDING);
        assertThat(savedCustomer.getCustomerNumber()).startsWith("CUS-");
        assertThat(response.customerNumber()).isEqualTo(savedCustomer.getCustomerNumber());
        assertThat(response.email()).isEqualTo(user.getEmail());
        verify(auditService).record(
                user.getId(),
                "CUSTOMER_CREATED",
                "CUSTOMER",
                savedCustomer.getId().toString(),
                "{\"customerNumber\":\"" + savedCustomer.getCustomerNumber() + "\"}"
        );
    }

    @Test
    void createCustomerProfileRejectsDuplicateProfile() {
        User user = user(Role.CUSTOMER);
        CreateCustomerRequest request = new CreateCustomerRequest("John", "Doe", "08012345678");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(customerRepository.existsByUserId(user.getId())).thenReturn(true);

        assertThatThrownBy(() -> customerService.createCustomerProfile(user.getEmail(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Customer profile already exists for this user");

        verify(customerRepository, never()).save(any(Customer.class));
    }

    @Test
    void createCustomerProfileRejectsNonCustomerUser() {
        User user = user(Role.ADMIN);
        CreateCustomerRequest request = new CreateCustomerRequest("John", "Doe", "08012345678");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> customerService.createCustomerProfile(user.getEmail(), request))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Only customer users can create a customer profile");

        verify(customerRepository, never()).save(any(Customer.class));
    }

    @Test
    void getCustomerByIdReturnsCustomer() {
        Customer customer = customer(user(Role.CUSTOMER));
        when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));

        CustomerResponse response = customerService.getCustomerById(customer.getId());

        assertThat(response.id()).isEqualTo(customer.getId());
        assertThat(response.customerNumber()).isEqualTo(customer.getCustomerNumber());
    }

    @Test
    void getCustomerByCustomerNumberReturnsCustomer() {
        Customer customer = customer(user(Role.CUSTOMER));
        when(customerRepository.findByCustomerNumber(customer.getCustomerNumber())).thenReturn(Optional.of(customer));

        CustomerResponse response = customerService.getCustomerByCustomerNumber(customer.getCustomerNumber());

        assertThat(response.id()).isEqualTo(customer.getId());
        assertThat(response.customerNumber()).isEqualTo(customer.getCustomerNumber());
    }

    @Test
    void getCurrentCustomerProfileReturnsProfileForAuthenticatedUser() {
        User user = user(Role.CUSTOMER);
        Customer customer = customer(user);

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(customerRepository.findByUserId(user.getId())).thenReturn(Optional.of(customer));

        CustomerResponse response = customerService.getCurrentCustomerProfile(user.getEmail());

        assertThat(response.id()).isEqualTo(customer.getId());
        assertThat(response.email()).isEqualTo(user.getEmail());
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
}
