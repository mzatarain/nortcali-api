package com.nortcali.api.service.impl;

import com.nortcali.api.dto.response.EmployeeRoleResponse;
import com.nortcali.api.entity.EmployeeRole;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.mapper.EmployeeRoleMapper;
import com.nortcali.api.repository.EmployeeRoleRepository;
import com.nortcali.api.service.EmployeeRoleService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
@Slf4j
public class EmployeeRoleServiceImpl implements EmployeeRoleService {

    private final EmployeeRoleRepository repo;
    private final EmployeeRoleMapper mapper;

    public EmployeeRoleServiceImpl(EmployeeRoleRepository repo, EmployeeRoleMapper mapper) {
        this.repo = repo;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeRoleResponse> getAll() {
        return repo.findByIsActiveTrueOrderByNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeRoleResponse getById(Long id) {
        return mapper.toResponse(findOrThrow(id));
    }

    private EmployeeRole findOrThrow(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("EmployeeRole", id));
    }
}
