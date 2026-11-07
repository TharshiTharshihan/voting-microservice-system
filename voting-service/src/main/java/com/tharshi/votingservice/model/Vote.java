package com.tharshi.votingservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * Model layer: one person's choice in one poll.
 * The unique constraint makes the database itself refuse a second vote from an email.
 * The email is stored as plain text because users live in auth-service's own database.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(
        name = "uk_vote_poll_voter",
        columnNames = {"poll_id", "voter_email"}))
public class Vote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "poll_id", nullable = false)
    private Poll poll;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "option_id", nullable = false)
    private PollOption option;

    @Column(name = "voter_email", nullable = false, length = 254)
    private String voterEmail;

    @Column(nullable = false)
    private Instant castAt;

    protected Vote() {
    }

    public Vote(Poll poll, PollOption option, String voterEmail) {
        this.poll = poll;
        this.option = option;
        this.voterEmail = voterEmail;
        this.castAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Poll getPoll() {
        return poll;
    }

    public PollOption getOption() {
        return option;
    }

    public String getVoterEmail() {
        return voterEmail;
    }

    public Instant getCastAt() {
        return castAt;
    }
}
