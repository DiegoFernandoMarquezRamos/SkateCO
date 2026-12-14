package com.ud4.skateco.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "validaciones_spot",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_validacion_usuario_spot",
                columnNames = {"spot_id", "usuario_id"}
        )
)
public class ValidacionSpot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "spot_id", nullable = false)
    private Spot spot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "voto_positivo", nullable = false)
    private boolean votoPositivo;

    @Column(name = "fecha_voto", nullable = false)
    private OffsetDateTime fechaVoto = OffsetDateTime.now();

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Spot getSpot() {
        return spot;
    }

    public void setSpot(Spot spot) {
        this.spot = spot;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    public boolean isVotoPositivo() {
        return votoPositivo;
    }

    public void setVotoPositivo(boolean votoPositivo) {
        this.votoPositivo = votoPositivo;
    }

    public OffsetDateTime getFechaVoto() {
        return fechaVoto;
    }

    public void setFechaVoto(OffsetDateTime fechaVoto) {
        this.fechaVoto = fechaVoto;
    }
}
