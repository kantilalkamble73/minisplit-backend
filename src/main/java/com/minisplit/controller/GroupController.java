package com.minisplit.controller;

import com.minisplit.dto.GroupDtos.CreateGroupRequest;
import com.minisplit.dto.GroupDtos.GroupDetailResponse;
import com.minisplit.dto.GroupDtos.GroupResponse;
import com.minisplit.service.GroupService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
public class GroupController 
{

    private final GroupService groupService;

    @PostMapping
    public ResponseEntity<GroupResponse> createGroup(@Valid @RequestBody CreateGroupRequest request) 
    {
        return ResponseEntity.status(HttpStatus.CREATED).body(groupService.createGroup(request));
    }

    @GetMapping
    public ResponseEntity<List<GroupResponse>> listMyGroups() {
        return ResponseEntity.ok(groupService.listMyGroups());
    }

    @GetMapping("/{id}")
    public ResponseEntity<GroupDetailResponse> getGroupDetail(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(groupService.getGroupDetail(id));
    }
}
