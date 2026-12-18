package com.example.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Optional;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@EnableJpaRepositories(considerNestedRepositories = true)
public class CustomerApplication {

    public static void main(String[] args) {
        SpringApplication.run(CustomerApplication.class, args);
    }

    @RestController
    @RequestMapping("/customers")
    static class CustomerController {
        private final CustomerWebMapper mapper;
        private final ChangeDisplayNameUseCase changeDisplayName;

        CustomerController(CustomerWebMapper mapper, ChangeDisplayNameUseCase changeDisplayName) {
            this.mapper = mapper;
            this.changeDisplayName = changeDisplayName;
        }

        @PutMapping("/{id}/display-name")
        CustomerResponse changeDisplayName(@PathVariable("id") long id, @RequestBody ChangeDisplayNameRequest request) {
            return mapper.toResponse(changeDisplayName.handle(mapper.toCommand(id, request)));
        }
    }

    record ChangeDisplayNameRequest(String displayName) {}

    record CustomerResponse(long id, String displayName) {}

    @Component
    static class CustomerWebMapper {
        ChangeDisplayNameCommand toCommand(long customerId, ChangeDisplayNameRequest request) {
            return new ChangeDisplayNameCommand(customerId, request.displayName());
        }

        CustomerResponse toResponse(Customer customer) {
            return new CustomerResponse(customer.getId(), customer.getDisplayName());
        }
    }

    record ChangeDisplayNameCommand(long customerId, String displayName) {}

    interface ChangeDisplayNameUseCase {
        Customer handle(ChangeDisplayNameCommand command);
    }

    @Service
    static class ChangeDisplayNameService implements ChangeDisplayNameUseCase {
        private final ChangeDisplayNameValidator validator;
        private final LoadCustomerPort loadCustomer;
        private final DisplayNamePolicy policy;
        private final SaveCustomerPort saveCustomer;

        ChangeDisplayNameService(ChangeDisplayNameValidator validator, LoadCustomerPort loadCustomer,
                                 DisplayNamePolicy policy, SaveCustomerPort saveCustomer) {
            this.validator = validator;
            this.loadCustomer = loadCustomer;
            this.policy = policy;
            this.saveCustomer = saveCustomer;
        }

        @Override
        @Transactional
        public Customer handle(ChangeDisplayNameCommand command) {
            validator.validate(command);
            Customer customer = loadCustomer.load(command.customerId())
                    .orElseThrow(() -> new CustomerNotFoundException(command.customerId()));
            customer.setDisplayName(policy.normalize(command.displayName()));
            return saveCustomer.save(customer);
        }
    }

    @Component
    static class ChangeDisplayNameValidator {
        void validate(ChangeDisplayNameCommand command) {
            if (command.displayName() == null || command.displayName().isBlank()) {
                throw new InvalidDisplayNameException();
            }
        }
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    static class InvalidDisplayNameException extends RuntimeException {
        InvalidDisplayNameException() {
            super("display name is required");
        }
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    static class CustomerNotFoundException extends RuntimeException {
        CustomerNotFoundException(long customerId) {
            super("customer " + customerId + " not found");
        }
    }

    interface LoadCustomerPort {
        Optional<Customer> load(long customerId);
    }

    interface SaveCustomerPort {
        Customer save(Customer customer);
    }

    static class Customer {
        private Long id;
        private String displayName;

        Customer(Long id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        Long getId() {
            return id;
        }

        void setId(Long id) {
            this.id = id;
        }

        String getDisplayName() {
            return displayName;
        }

        void setDisplayName(String displayName) {
            this.displayName = displayName;
        }
    }

    @Component
    static class DisplayNamePolicy {
        String normalize(String raw) {
            return raw.trim();
        }
    }

    @Component
    static class CustomerPersistenceAdapter implements LoadCustomerPort, SaveCustomerPort {
        private final CustomerJpaRepository repository;
        private final CustomerEntityMapper mapper;

        CustomerPersistenceAdapter(CustomerJpaRepository repository, CustomerEntityMapper mapper) {
            this.repository = repository;
            this.mapper = mapper;
        }

        @Override
        public Optional<Customer> load(long customerId) {
            return repository.findById(customerId).map(mapper::toDomain);
        }

        @Override
        public Customer save(Customer customer) {
            return mapper.toDomain(repository.save(mapper.toEntity(customer)));
        }
    }

    @Component
    static class CustomerEntityMapper {
        Customer toDomain(CustomerEntity entity) {
            return new Customer(entity.getId(), entity.getDisplayName());
        }

        CustomerEntity toEntity(Customer customer) {
            CustomerEntity entity = new CustomerEntity();
            entity.setId(customer.getId());
            entity.setDisplayName(customer.getDisplayName());
            return entity;
        }
    }

    @Entity
    @Table(name = "customer")
    static class CustomerEntity {
        @Id
        private Long id;

        @Column(name = "display_name", nullable = false)
        private String displayName;

        Long getId() {
            return id;
        }

        void setId(Long id) {
            this.id = id;
        }

        String getDisplayName() {
            return displayName;
        }

        void setDisplayName(String displayName) {
            this.displayName = displayName;
        }
    }

    interface CustomerJpaRepository extends JpaRepository<CustomerEntity, Long> {
    }
}
