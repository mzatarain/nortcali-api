package com.nortcali.api.service.impl;

import com.nortcali.api.dto.response.EmployeeRoleResponse;
import com.nortcali.api.entity.EmployeeRole;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.mapper.EmployeeRoleMapper;
import com.nortcali.api.repository.EmployeeRoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeRoleServiceImplTest {

    @Mock EmployeeRoleRepository repo;
    @Mock EmployeeRoleMapper mapper;

    @InjectMocks
    EmployeeRoleServiceImpl service;

    // ── helpers ────────────────────────────────────────────────────────────────

    private EmployeeRole role(Long id, String name, boolean active) {
        EmployeeRole r = new EmployeeRole();
        r.setId(id);
        r.setName(name);
        r.setDescription("Descripción de " + name);
        r.setActive(active);
        return r;
    }

    // ── getAll ─────────────────────────────────────────────────────────────────

    @Test
    void getAll_devuelveSoloActivos_ordenadosPorNombre() {
        EmployeeRole admin = role(1L, "ADMIN", true);
        EmployeeRole waiter = role(2L, "WAITER", true);
        when(repo.findByIsActiveTrueOrderByNameAsc()).thenReturn(List.of(admin, waiter));
        when(mapper.toResponse(admin)).thenReturn(mock(EmployeeRoleResponse.class));
        when(mapper.toResponse(waiter)).thenReturn(mock(EmployeeRoleResponse.class));

        List<EmployeeRoleResponse> result = service.getAll();

        assertThat(result).hasSize(2);
        verify(repo).findByIsActiveTrueOrderByNameAsc();
    }

    // ── getById ────────────────────────────────────────────────────────────────

    @Test
    void getById_existente_devuelveResponse() {
        EmployeeRole r = role(1L, "ADMIN", true);
        when(repo.findById(1L)).thenReturn(Optional.of(r));
        when(mapper.toResponse(r)).thenReturn(mock(EmployeeRoleResponse.class));

        service.getById(1L);

        verify(mapper).toResponse(r);
    }

    @Test
    void getById_noEncontrado_lanzaResourceNotFoundException() {
        when(repo.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
