package com.leisurebook.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "users") // "user" is a reserved word in PostgreSQL, so the table is "users"
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // Hibernate needs a no-argument constructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;

    private String fullName;

    // The database fills it with DEFAULT now(); Hibernate never writes it
    @Column(insertable = false, updatable = false)
    private Instant createdAt;
}
