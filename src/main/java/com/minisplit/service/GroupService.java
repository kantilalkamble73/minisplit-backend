package com.minisplit.service;

import com.minisplit.dto.GroupDtos.ActivityItem;
import com.minisplit.dto.GroupDtos.CreateGroupRequest;
import com.minisplit.dto.GroupDtos.GroupDetailResponse;
import com.minisplit.dto.GroupDtos.GroupResponse;
import com.minisplit.dto.UserSummary;
import com.minisplit.entity.Expense;
import com.minisplit.entity.Group;
import com.minisplit.entity.Settlement;
import com.minisplit.entity.User;
import com.minisplit.exception.BadRequestException;
import com.minisplit.exception.ForbiddenException;
import com.minisplit.exception.ResourceNotFoundException;
import com.minisplit.repository.ExpenseRepository;
import com.minisplit.repository.GroupRepository;
import com.minisplit.repository.SettlementRepository;
import com.minisplit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class GroupService {

    private final GroupRepository groupRepository;
    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;
    private final SettlementRepository settlementRepository;
    private final CurrentUserProvider currentUserProvider;

    @Transactional
    public GroupResponse createGroup(CreateGroupRequest request) {
        User creator = currentUserProvider.getCurrentUser();

        List<String> normalizedEmails = request.getMemberEmails().stream()
                .map(e -> e.trim().toLowerCase())
                .distinct()
                .collect(Collectors.toList());

        List<User> members = userRepository.findByEmailIn(normalizedEmails);

        if (members.size() != normalizedEmails.size()) {
            Set<String> found = members.stream().map(User::getEmail).collect(Collectors.toSet());
            List<String> missing = normalizedEmails.stream().filter(e -> !found.contains(e)).toList();
            throw new BadRequestException("These users are not registered: " + String.join(", ", missing));
        }

        Group group = Group.builder()
                .name(request.getName().trim())
                .build();

        group.getMembers().add(creator);
        group.getMembers().addAll(members);

        group = groupRepository.save(group);

        return toGroupResponse(group);
    }

    @Transactional(readOnly = true)
    public List<GroupResponse> listMyGroups() {
        User current = currentUserProvider.getCurrentUser();
        return groupRepository.findAllByMemberId(current.getId()).stream()
                .map(this::toGroupResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public GroupDetailResponse getGroupDetail(UUID groupId) {
        Group group = getGroupAndCheckMembership(groupId);

        List<ActivityItem> expenseActivity = expenseRepository.findByGroupId(groupId)
                .stream()
                .map(expense -> toActivityItem(expense))
                .collect(Collectors.toList());

        List<ActivityItem> settlementActivity = settlementRepository.findByGroupId(groupId)
                .stream()
                .map(settlement -> toActivityItem(settlement))
                .collect(Collectors.toList());
        
        List<ActivityItem> combined = Stream.concat(
                        expenseActivity.stream(),
                        settlementActivity.stream())
                .sorted(Comparator.comparing(ActivityItem::getCreatedAt).reversed())
                .collect(Collectors.toList());

        return GroupDetailResponse.builder()
                .id(group.getId())
                .name(group.getName())
                .members(group.getMembers()
                        .stream()
                        .map(this::toUserSummary)
                        .collect(Collectors.toList()))
                .recentActivity(combined)
                .createdAt(group.getCreatedAt())
                .build();
    }

    /**
     * Fetches the group and verifies the current authenticated user is a member.
     * Used by other services (Expense/Balance/Settlement) to enforce access control.
     */
    @Transactional(readOnly = true)
    public Group getGroupAndCheckMembership(UUID groupId) {
        Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));

        User current = currentUserProvider.getCurrentUser();
        boolean isMember = group.getMembers().stream().anyMatch(m -> m.getId().equals(current.getId()));

        if (!isMember) {
            throw new ForbiddenException("You are not a member of this group");
        }

        return group;
    }

    private ActivityItem toActivityItem(Expense expense) {
        return ActivityItem.builder()
                .type("EXPENSE")
                .id(expense.getId())
                .description(expense.getDescription())
                .amount(expense.getAmount())
                .actorName(expense.getPaidBy().getName())
                .targetName(null)
                .createdAt(expense.getCreatedAt())
                .build();
    }

    private ActivityItem toActivityItem(Settlement settlement) {
        return ActivityItem.builder()
                .type("SETTLEMENT")
                .id(settlement.getId())
                .description("Settlement")
                .amount(settlement.getAmount())
                .actorName(settlement.getPaidBy().getName())
                .targetName(settlement.getPaidTo().getName())
                .createdAt(settlement.getCreatedAt())
                .build();
    }

    private GroupResponse toGroupResponse(Group group) {
        return GroupResponse.builder()
                .id(group.getId())
                .name(group.getName())
                .members(group.getMembers().stream().map(this::toUserSummary).collect(Collectors.toList()))
                .createdAt(group.getCreatedAt())
                .build();
    }

    private UserSummary toUserSummary(User user) {
        return UserSummary.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .build();
    }
}
