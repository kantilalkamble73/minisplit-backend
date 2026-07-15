package com.minisplit.service;

import com.minisplit.dto.SettlementDtos.SettleUpRequest;
import com.minisplit.dto.SettlementDtos.SettlementResponse;
import com.minisplit.entity.Group;
import com.minisplit.entity.Settlement;
import com.minisplit.entity.User;
import com.minisplit.exception.BadRequestException;
import com.minisplit.exception.ResourceNotFoundException;
import com.minisplit.repository.SettlementRepository;
import com.minisplit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SettlementService {

    private final SettlementRepository settlementRepository;
    private final UserRepository userRepository;
    private final GroupService groupService;

    /**
     * Records that `paidById` paid `paidToId` a specific amount outside the app.
     *
     * Design decision (documented in README): if the amount exceeds what was actually
     * owed between the two members, we ALLOW it rather than rejecting it - the extra
     * amount simply flips/overshoots their balance, exactly like an accidental overpayment
     * would in real life. The group's net balances always reflect the true recorded history.
     */
    @Transactional
    public SettlementResponse recordSettlement(UUID groupId, SettleUpRequest request) {
        Group group = groupService.getGroupAndCheckMembership(groupId);

        if (request.getPaidById().equals(request.getPaidToId())) {
            throw new BadRequestException("paidById and paidToId must be different users");
        }

        Set<UUID> memberIds = group.getMembers().stream().map(User::getId).collect(Collectors.toSet());
        if (!memberIds.contains(request.getPaidById())) {
            throw new BadRequestException("paidById must be a member of the group");
        }
        if (!memberIds.contains(request.getPaidToId())) {
            throw new BadRequestException("paidToId must be a member of the group");
        }

        User paidBy = userRepository.findById(request.getPaidById())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.getPaidById()));
        User paidTo = userRepository.findById(request.getPaidToId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.getPaidToId()));

        Settlement settlement = Settlement.builder()
                .group(group)
                .paidBy(paidBy)
                .paidTo(paidTo)
                .amount(request.getAmount().setScale(2, java.math.RoundingMode.HALF_UP))
                .build();

        settlement = settlementRepository.save(settlement);

        return toResponse(settlement);
    }

    @Transactional(readOnly = true)
    public List<SettlementResponse> listSettlements(UUID groupId) {
        groupService.getGroupAndCheckMembership(groupId);
        return settlementRepository.findByGroupIdOrderByCreatedAtDesc(groupId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    private SettlementResponse toResponse(Settlement settlement) {
        return SettlementResponse.builder()
                .id(settlement.getId())
                .paidById(settlement.getPaidBy().getId())
                .paidByName(settlement.getPaidBy().getName())
                .paidToId(settlement.getPaidTo().getId())
                .paidToName(settlement.getPaidTo().getName())
                .amount(settlement.getAmount())
                .createdAt(settlement.getCreatedAt())
                .build();
    }
}
