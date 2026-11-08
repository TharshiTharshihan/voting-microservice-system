package com.tharshi.votingservice.service;

import com.tharshi.votingservice.dto.OptionRequest;
import com.tharshi.votingservice.dto.PollRequest;
import com.tharshi.votingservice.exception.ApiException;
import com.tharshi.votingservice.model.Poll;
import com.tharshi.votingservice.model.PollOption;
import com.tharshi.votingservice.repo.PollRepo;
import com.tharshi.votingservice.repo.VoteRepo;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service layer: adding, editing and deleting questions.
 * An option that already has votes can be renamed but not removed, so editing
 * never deletes votes. Deleting the whole question is the only way to remove them.
 */
@Service
public class AdminPollService {

    private final PollRepo pollRepo;
    private final VoteRepo voteRepo;

    public AdminPollService(PollRepo pollRepo, VoteRepo voteRepo) {
        this.pollRepo = pollRepo;
        this.voteRepo = voteRepo;
    }

    @Transactional
    public Long create(PollRequest request) {
        List<String> labels = cleanLabels(request.options());
        Poll poll = new Poll(request.question().trim(), cleanNote(request.note()), labels);
        return pollRepo.save(poll).getId();
    }

    @Transactional
    public void update(Long pollId, PollRequest request) {
        Poll poll = findPoll(pollId);
        List<String> labels = cleanLabels(request.options());

        Map<Long, PollOption> current = poll.getOptions().stream()
                .collect(Collectors.toMap(PollOption::getId, Function.identity()));
        Set<Long> kept = new HashSet<>();
        for (OptionRequest option : request.options()) {
            if (option.id() == null) {
                continue;
            }
            if (!current.containsKey(option.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "That option isn't part of this question.");
            }
            if (!kept.add(option.id())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Each option must be different.");
            }
        }

        for (PollOption option : poll.getOptions()) {
            if (!kept.contains(option.getId()) && voteRepo.countByOptionId(option.getId()) > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "\"" + option.getLabel()
                        + "\" has votes, so it can't be removed. Delete the whole question to remove its votes.");
            }
        }

        poll.update(request.question().trim(), cleanNote(request.note()));
        poll.getOptions().removeIf(option -> !kept.contains(option.getId()));
        for (int i = 0; i < request.options().size(); i++) {
            Long id = request.options().get(i).id();
            if (id == null) {
                poll.addOption(labels.get(i), i);
            } else {
                current.get(id).update(labels.get(i), i);
            }
        }

        try {
            pollRepo.saveAndFlush(poll);
        } catch (DataIntegrityViolationException e) {
            // Someone voted for a removed option between the check above and this save.
            throw new ApiException(HttpStatus.CONFLICT,
                    "Someone just voted for an option you removed. Reload and try again.");
        }
    }

    /** Deletes the question, its options and every vote cast on it. */
    @Transactional
    public void delete(Long pollId) {
        Poll poll = findPoll(pollId);
        voteRepo.deleteByPollId(pollId);
        pollRepo.delete(poll);
        try {
            pollRepo.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Someone voted while the question was being deleted. Try again.");
        }
    }

    private Poll findPoll(Long pollId) {
        return pollRepo.findById(pollId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "That question doesn't exist."));
    }

    private static String cleanNote(String note) {
        return note == null ? "" : note.trim();
    }

    private static List<String> cleanLabels(List<OptionRequest> options) {
        List<String> labels = options.stream().map(option -> option.label().trim()).toList();
        Set<String> seen = new HashSet<>();
        for (String label : labels) {
            if (!seen.add(label.toLowerCase(Locale.ROOT))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Each option must be different.");
            }
        }
        return labels;
    }
}
