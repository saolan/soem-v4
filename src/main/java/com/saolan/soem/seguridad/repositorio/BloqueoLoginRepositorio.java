package com.saolan.soem.seguridad.repositorio;

import java.time.OffsetDateTime;
import java.util.Optional;

import com.saolan.soem.seguridad.modelo.BloqueoLogin;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaDelete;
import jakarta.persistence.criteria.Root;

/**
 * Acceso a datos de {@link BloqueoLogin}: consulta del bloqueo vigente,
 * registro atomico de un intento fallido y limpieza tras un login correcto.
 */
@ApplicationScoped
public class BloqueoLoginRepositorio {

    /**
     * Upsert atomico (PostgreSQL {@code ON CONFLICT}): dos intentos simultaneos
     * no pierden incrementos. SQL nativo porque JPA no tiene upsert; todos los
     * valores van como parametros.
     * <ul>
     * <li>Si el ultimo fallo es anterior a {@code :inicioVentana}, el contador
     * vuelve a 1: solo cuentan los fallos consecutivos recientes.</li>
     * <li>Al llegar a {@code :maxIntentos} se fija {@code bloqueado_hasta} y el
     * contador vuelve a 0 para el periodo siguiente.</li>
     * </ul>
     */
    private static final String REGISTRAR_FALLO = """
            INSERT INTO bloqueo_login AS b (persona_id, intentos_fallidos, fecha_hora_ultimo_fallo, bloqueado_hasta)
            VALUES (:personaId, 1, :ahora, CASE WHEN 1 >= :maxIntentos THEN CAST(:bloqueadoHasta AS TIMESTAMPTZ) END)
            ON CONFLICT (persona_id) DO UPDATE SET
               intentos_fallidos = CASE
                  WHEN b.fecha_hora_ultimo_fallo < :inicioVentana THEN 1
                  WHEN b.intentos_fallidos + 1 >= :maxIntentos THEN 0
                  ELSE b.intentos_fallidos + 1 END,
               bloqueado_hasta = CASE
                  WHEN b.fecha_hora_ultimo_fallo >= :inicioVentana AND b.intentos_fallidos + 1 >= :maxIntentos
                     THEN CAST(:bloqueadoHasta AS TIMESTAMPTZ)
                  ELSE b.bloqueado_hasta END,
               fecha_hora_ultimo_fallo = :ahora
            RETURNING b.bloqueado_hasta
            """;

    @PersistenceContext
    private EntityManager entityManager;

    public Optional<BloqueoLogin> buscarPorPersona(Integer personaId) {
        return Optional.ofNullable(entityManager.find(BloqueoLogin.class, personaId));
    }

    /**
     * Registra un intento fallido y devuelve el fin del bloqueo si este
     * intento lo activo o ya habia uno registrado; vacio si no hay bloqueo.
     */
    public Optional<OffsetDateTime> registrarFallo(Integer personaId, OffsetDateTime ahora, int maxIntentos,
            OffsetDateTime inicioVentana, OffsetDateTime bloqueadoHasta) {
        Object resultado = entityManager.createNativeQuery(REGISTRAR_FALLO, OffsetDateTime.class)
                .setParameter("personaId", personaId)
                .setParameter("ahora", ahora)
                .setParameter("maxIntentos", maxIntentos)
                .setParameter("inicioVentana", inicioVentana)
                .setParameter("bloqueadoHasta", bloqueadoHasta)
                .getSingleResult();
        return Optional.ofNullable((OffsetDateTime) resultado)
                .filter(fin -> fin.isAfter(ahora));
    }

    /** Elimina el registro de intentos tras un inicio de sesion correcto. */
    public void limpiar(Integer personaId) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaDelete<BloqueoLogin> delete = criteriaBuilder.createCriteriaDelete(BloqueoLogin.class);
        Root<BloqueoLogin> raiz = delete.from(BloqueoLogin.class);
        delete.where(criteriaBuilder.equal(raiz.get("personaId"), personaId));
        entityManager.createQuery(delete).executeUpdate();
    }
}
