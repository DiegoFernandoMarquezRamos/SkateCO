package com.ud4.skateco.repository;

import com.ud4.skateco.entity.CredencialUsuario;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CredencialUsuarioRepository extends JpaRepository<CredencialUsuario, UUID> {
}
