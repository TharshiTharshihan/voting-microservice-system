package com.tharshi.votingservice.service;

import com.tharshi.votingservice.dto.AdminStatsResponse;
import com.tharshi.votingservice.dto.OptionResponse;
import com.tharshi.votingservice.dto.PollResponse;
import com.tharshi.votingservice.exception.ApiException;
import com.tharshi.votingservice.model.Poll;
import com.tharshi.votingservice.model.PollOption;
import com.tharshi.votingservice.model.Vote;
import com.tharshi.votingservice.repo.OptionCount;
import com.tharshi.votingservice.repo.PollOptionRepo;
import com.tharshi.votingservice.repo.PollRepo;
import com.tharshi.votingservice.repo.VoteRepo;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Service layer: the voting rules. */
@Service
public class PollService {

    private final PollRepo pollRepo;
    private final PollOptionRepo pollOptionRepo;
    private final VoteRepo voteRepo;

    public PollService(PollRepo pollRepo, PollOptionRepo pollOptionRepo, VoteRepo voteRepo) {
        this.pollRepo = pollRepo;
        this.pollOptionRepo = pollOptionRepo;
        this.voteRepo = voteRepo;
    }

    @Transactional(readOnly = true)
    public List<PollResponse> listPolls(String voterEmail) {
        Map<Long, Long> counts = countsByOption();
        Map<Long, Long> myVotes = voteRepo.findByVoterEmail(voterEmail).stream()
                .collect(Collectors.toMap(vote -> vote.getPoll().getId(), vote -> vote.getOption().getId()));

        return pollRepo.findAllByOrderByIdAsc().stream()
                .map(poll -> {
                    Long myOptionId = myVotes.get(poll.getId());
                    return toResponse(poll, counts, myOptionId, myOptionId != null);
                })
                .toList();
    }

    /** Every poll's results, whether or not the admin has voted. */
    @Transactional(readOnly = true)
    public AdminStatsResponse adminStats() {
        Map<Long, Long> counts = countsByOption();
        List<PollResponse> polls = pollRepo.findAllByOrderByIdAsc().stream()
                .map(poll -> toResponse(poll, counts, null, true))
                .toList();
        return new AdminStatsResponse(voteRepo.countDistinctVoters(), voteRepo.count(), polls);
    }

    /** One vote per email in each poll. A vote can't be changed once it's cast. */
    @Transactional
    public PollResponse castVote(Long pollId, Long optionId, String voterEmail) {
        Poll poll = pollRepo.findById(pollId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "That poll doesn't exist."));
        PollOption option = pollOptionRepo.findByIdAndPollId(optionId, pollId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "That option isn't part of this poll."));

        if (voteRepo.existsByPollIdAndVoterEmail(pollId, voterEmail)) {
            throw alreadyVoted();
        }
        try {
            voteRepo.saveAndFlush(new Vote(poll, option, voterEmail));
        } catch (DataIntegrityViolationException e) {
            // Two requests passed the check above together. The database's unique
            // rule on (poll, voter_email) is what finally stops the second vote.
            throw alreadyVoted();
        }
        return toResponse(poll, countsByOption(), option.getId(), true);
    }

    private ApiException alreadyVoted() {
        return new ApiException(HttpStatus.CONFLICT, "This email has already voted in this poll.");
    }

    private Map<Long, Long> countsByOption() {
        return voteRepo.countVotesByOption().stream()
                .collect(Collectors.toMap(OptionCount::getOptionId, OptionCount::getTotal));
    }

    private PollResponse toResponse(Poll poll, Map<Long, Long> counts, Long myOptionId, boolean showResults) {
        long total = poll.getOptions().stream()
                .mapToLong(option -> counts.getOrDefault(option.getId(), 0L))
                .sum();

        List<OptionResponse> options = poll.getOptions().stream()
                .map(option -> {
                    if (!showResults) {
                        return new OptionResponse(option.getId(), option.getLabel(), null, null);
                    }
                    long votes = counts.getOrDefault(option.getId(), 0L);
                    int percent = total == 0 ? 0 : (int) Math.round(votes * 100.0 / total);
                    return new OptionResponse(option.getId(), option.getLabel(), votes, percent);
                })
                .toList();

        return new PollResponse(poll.getId(), poll.getQuestion(), poll.getNote(), total, myOptionId, options);
    }
}
