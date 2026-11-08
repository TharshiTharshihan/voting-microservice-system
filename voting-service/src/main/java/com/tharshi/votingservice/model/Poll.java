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

    // orphanRemoval deletes an option's row when it's taken out of this list.
    @OneToMany(mappedBy = "poll", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    private List<PollOption> options = new ArrayList<>();

    protected Poll() {
    }

    public Poll(String question, String note, List<String> optionLabels) {
        this.question = question;
        this.note = note;
        for (int i = 0; i < optionLabels.size(); i++) {
            addOption(optionLabels.get(i), i);
        }
    }

    public void update(String question, String note) {
        this.question = question;
        this.note = note;
    }

    public void addOption(String label, int displayOrder) {
        options.add(new PollOption(this, label, displayOrder));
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
