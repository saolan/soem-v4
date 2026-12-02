package com.saolan.soem.seguridad.modelo;

import java.io.Serializable;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Intentos fallidos de inicio de sesion de una persona (tabla
 * {@code bloqueo_login}, migracion V14). Solo se lee desde la aplicacion: el
 * contador lo actualiza {@code BloqueoLoginRepositorio.registrarFallo} con un
 * upsert atomico.
 * <p>
 * No extiende {@code EntidadAuditable}: la tabla no tiene columnas de
 * auditoria, para que los intentos fallidos no figuren como modificaciones
 * del usuario.
 */
@Entity
@Table(name = "bloqueo_login")
public class BloqueoLogin implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "persona_id")
    private Integer personaId;

    @Column(name = "intentos_fallidos", nullable = false)
    private Integer intentosFallidos;

    @Column(name = "fecha_hora_ultimo_fallo", nullable = false)
    private OffsetDateTime fechaHoraUltimoFallo;

    @Column(name = "bloqueado_hasta")
    private OffsetDateTime bloqueadoHasta;

    public Integer getPersonaId() {
        return personaId;
    }

    public void setPersonaId(Integer personaId) {
        this.personaId = personaId;
    }

    public Integer getIntentosFallidos() {
        return intentosFallidos;
    }

    public void setIntentosFallidos(Integer intentosFallidos) {
        this.intentosFallidos = intentosFallidos;
    }

    public OffsetDateTime getFechaHoraUltimoFallo() {
        return fechaHoraUltimoFallo;
    }

    public void setFechaHoraUltimoFallo(OffsetDateTime fechaHoraUltimoFallo) {
        this.fechaHoraUltimoFallo = fechaHoraUltimoFallo;
    }

    public OffsetDateTime getBloqueadoHasta() {
        return bloqueadoHasta;
    }

    public void setBloqueadoHasta(OffsetDateTime bloqueadoHasta) {
        this.bloqueadoHasta = bloqueadoHasta;
    }

    /** {@code true} si la cuenta sigue bloqueada en el instante indicado. */
    public boolean estaBloqueado(OffsetDateTime ahora) {
        return bloqueadoHasta != null && bloqueadoHasta.isAfter(ahora);
    }

    @Override
    public boolean equals(Object otro) {
        if (this == otro) {
            return true;
        }
        if (!(otro instanceof BloqueoLogin otroBloqueo)) {
            return false;
        }
        return personaId != null && personaId.equals(otroBloqueo.personaId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
