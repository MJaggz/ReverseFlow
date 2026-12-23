package com.reserveflow.seats;

import com.reserveflow.events.Venue;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "seats")
public class Seat {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @Column(nullable = false, length = 64)
    private String section;

    @Column(name = "row_label", nullable = false, length = 32)
    private String rowLabel;

    @Column(name = "seat_number", nullable = false)
    private int seatNumber;

    @Column(name = "map_x")
    private Integer mapX;

    @Column(name = "map_y")
    private Integer mapY;

    protected Seat() { }

    public Seat(UUID id, Venue venue, String section, String rowLabel, int seatNumber,
                Integer mapX, Integer mapY) {
        this.id = id;
        this.venue = venue;
        this.section = section;
        this.rowLabel = rowLabel;
        this.seatNumber = seatNumber;
        this.mapX = mapX;
        this.mapY = mapY;
    }

    public UUID getId() { return id; }
    public Venue getVenue() { return venue; }
    public String getSection() { return section; }
    public String getRowLabel() { return rowLabel; }
    public int getSeatNumber() { return seatNumber; }
    public Integer getMapX() { return mapX; }
    public Integer getMapY() { return mapY; }
}
