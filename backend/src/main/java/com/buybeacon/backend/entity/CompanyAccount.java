package com.buybeacon.backend.entity;

import com.buybeacon.backend.model.CompanyRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "company_accounts")
public class CompanyAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", updatable = false)
    private Company company;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, updatable = false, length = 20)
    private CompanyRole role;

    @Column(length = 100)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(length = 30)
    private String phone;

    private String passwordHash;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false)
    private int tokenVersion;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected CompanyAccount() {
    }

    private CompanyAccount(Company company, CompanyRole role, String email, Instant createdAt) {
        this.company = company;
        this.role = role;
        this.email = email;
        this.createdAt = createdAt;
    }

    public static CompanyAccount admin(Company company, String email, String passwordHash, Instant createdAt) {
        CompanyAccount account = new CompanyAccount(company, CompanyRole.ADMIN, email, createdAt);
        account.passwordHash = passwordHash;
        return account;
    }

    public static CompanyAccount manager(Company company, String name, String email, String phone, Instant createdAt) {
        CompanyAccount account = new CompanyAccount(company, CompanyRole.MANAGER, email, createdAt);
        account.setContact(name, phone);
        return account;
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public CompanyRole getRole() {
        return role;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public void setContact(String name, String phone) {
        this.name = name;
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void changeEmail(String newEmail) {
        this.email = newEmail;
        this.passwordHash = null;
        revokeTokens();
    }

    public boolean hasPassword() {
        return passwordHash != null;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        revokeTokens();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled && !enabled) {
            revokeTokens();
        }
        this.enabled = enabled;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    public void revokeTokens() {
        tokenVersion++;
    }
}
