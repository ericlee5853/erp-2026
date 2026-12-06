package com.example.ERPsystem;

import jakarta.persistence.*;
import java.util.Optional;
import org.springframework.data.repository.Repository;

// Authentication reads only the login columns. Never serialize this entity.
@Entity
@Table(name = "employee")
class Account {
    @Id
    @Column(name = "employee_id")
    Long id;
    @Column(name = "employee_number")
    String employeeNumber;
    @Column(name = "password_hash")
    String passwordHash;
    @Column(name = "is_active")
    boolean active;

    protected Account() {
    }
}

interface Accounts extends Repository<Account, Long> {
    Optional<Account> findByEmployeeNumberAndActiveTrue(String employeeNumber);
}
