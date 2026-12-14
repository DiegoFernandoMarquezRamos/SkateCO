package com.ud4.skateco.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

@Entity
@Table(name = "spots")
public class Spot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "creador_id")
    private Usuario creador;

    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "descripcion", columnDefinition = "TEXT")
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_suelo", length = 30)
    private EstadoSuelo estadoSuelo;

    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(name = "geometria", nullable = false, columnDefinition = "geography(Point, 4326)")
    private Point geometria;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoSpot estado = EstadoSpot.PUBLICADO;

    @Column(name = "fecha_creacion", nullable = false)
    private OffsetDateTime fechaCreacion = OffsetDateTime.now();

    @OneToMany(mappedBy = "spot", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ObstaculoSpot> obstaculos = new ArrayList<>();

    @OneToMany(mappedBy = "spot", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<FotoSpot> fotos = new ArrayList<>();

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Usuario getCreador() {
        return creador;
    }

    public void setCreador(Usuario creador) {
        this.creador = creador;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public EstadoSuelo getEstadoSuelo() {
        return estadoSuelo;
    }

    public void setEstadoSuelo(EstadoSuelo estadoSuelo) {
        this.estadoSuelo = estadoSuelo;
    }

    public Point getGeometria() {
        return geometria;
    }

    public void setGeometria(Point geometria) {
        this.geometria = geometria;
    }

    public EstadoSpot getEstado() {
        return estado;
    }

    public void setEstado(EstadoSpot estado) {
        this.estado = estado;
    }

    public OffsetDateTime getFechaCreacion() {
        return fechaCreacion;
    }

    public void setFechaCreacion(OffsetDateTime fechaCreacion) {
        this.fechaCreacion = fechaCreacion;
    }

    public List<ObstaculoSpot> getObstaculos() {
        return obstaculos;
    }

    public void setObstaculos(List<ObstaculoSpot> obstaculos) {
        this.obstaculos = obstaculos;
    }

    public List<FotoSpot> getFotos() {
        return fotos;
    }

    public void setFotos(List<FotoSpot> fotos) {
        this.fotos = fotos;
    }
}
