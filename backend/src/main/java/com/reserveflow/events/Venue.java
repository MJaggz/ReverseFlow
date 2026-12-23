package com.reserveflow.events;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "venues")
public class Venue {
    @Id
    private UUID id;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(length = 255)
    private String address;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Venue() { }

    public Venue(UUID id, String name, String timezone, String address) {
        this.id = id;
        this.name = name;
        this.timezone = timezone;
        this.address = address;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getTimezone() { return timezone; }
    public String getAddress() { return address; }
}
