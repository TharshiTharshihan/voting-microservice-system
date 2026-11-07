package com.tharshi.votingservice.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;

import java.util.ArrayList;
import java.util.List;

/** Model layer: one question people vote on. */
@Entity
public class Poll {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String question;

    @Column(nullable = false)
    private String note;

    @OneToMany(mappedBy = "poll", cascade = CascadeType.ALL)
    @OrderBy("displayOrder ASC")
    private List<PollOption> options = new ArrayList<>();

    protected Poll() {
    }

    public Poll(String question, String note, List<String> optionLabels) {
        this.question = question;
        this.note = note;
        for (int i = 0; i < optionLabels.size(); i++) {
            options.add(new PollOption(this, optionLabels.get(i), i));
        }
    }

    public Long getId() {
        return id;
    }

    public String getQuestion() {
        return question;
    }

    public String getNote() {
        return note;
    }

    public List<PollOption> getOptions() {
        return options;
    }
}
