package com.saolan.soem.seguridad.repositorio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.jboss.arquillian.container.test.api.Deployment;
import org.jboss.arquillian.junit5.ArquillianExtension;
import org.jboss.shrinkwrap.api.Archive;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.importer.ZipImporter;
import org.jboss.shrinkwrap.api.spec.WebArchive;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.saolan.soem.seguridad.modelo.BloqueoLogin;
import com.saolan.soem.seguridad.modelo.PersUsua;
import com.saolan.soem.seguridad.modelo.Persona;

import jakarta.annotation.Resource;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.UserTransaction;

/**
 * Test de integración de {@link BloqueoLoginRepositorio}: el upsert nativo
 * solo se puede verificar contra PostgreSQL. Requiere la migración V14
 * aplicada.
 */
@ExtendWith(ArquillianExtension.class)
class BloqueoLoginRepositorioIT {

    private static final int MAX_INTENTOS = 7;
    private static final long BLOQUEO_MINUTOS = 15;

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(BloqueoLoginRepositorioIT.class.getPackage());
        return war;
    }

    @Inject
    private BloqueoLoginRepositorio bloqueoLoginRepositorio;

    @PersistenceContext(unitName = "soemPU")
    private EntityManager entityManager;

    @Resource
    private UserTransaction userTransaction;

    private final List<Integer> idsPersona = new ArrayList<>();

    @AfterEach
    void limpiar() {
        ejecutarEnTransaccion(() -> {
            for (Integer id : idsPersona) {
                bloqueoLoginRepositorio.limpiar(id);
                PersUsua usuario = entityManager.find(PersUsua.class, id);
                if (usuario != null) {
                    entityManager.remove(usuario);
                }
                Persona persona = entityManager.find(Persona.class, id);
                if (persona != null) {
                    entityManager.remove(persona);
                }
            }
        });
    }

    @Test
    void registrarFallo_deberiaBloquearAlSeptimoIntento() {
        Integer personaId = crearUsuario();
        OffsetDateTime ahora = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);

        for (int intento = 1; intento < MAX_INTENTOS; intento++) {
            assertFalse(registrarFallo(personaId, ahora.plusSeconds(intento)).isPresent(),
                    "El intento " + intento + " no debe bloquear la cuenta");
        }
        OffsetDateTime septimo = ahora.plusSeconds(MAX_INTENTOS);
        Optional<OffsetDateTime> bloqueadoHasta = registrarFallo(personaId, septimo);

        assertTrue(bloqueadoHasta.isPresent());
        assertEquals(septimo.plusMinutes(BLOQUEO_MINUTOS).toInstant(), bloqueadoHasta.get().toInstant());
        BloqueoLogin bloqueo = buscar(personaId);
        assertEquals(0, bloqueo.getIntentosFallidos());
        assertTrue(bloqueo.estaBloqueado(septimo));
    }

    @Test
    void registrarFallo_deberiaReiniciarElContador_cuandoElUltimoFalloQuedoFueraDeLaVentana() {
        Integer personaId = crearUsuario();
        OffsetDateTime ahora = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
        for (int intento = 1; intento < MAX_INTENTOS; intento++) {
            registrarFallo(personaId, ahora);
        }

        Optional<OffsetDateTime> bloqueadoHasta = registrarFallo(personaId, ahora.plusMinutes(BLOQUEO_MINUTOS + 1));

        assertFalse(bloqueadoHasta.isPresent());
        assertEquals(1, buscar(personaId).getIntentosFallidos());
    }

    @Test
    void limpiar_deberiaEliminarElRegistroDeIntentos() {
        Integer personaId = crearUsuario();
        registrarFallo(personaId, OffsetDateTime.now());

        ejecutarEnTransaccion(() -> bloqueoLoginRepositorio.limpiar(personaId));

        assertEquals(null, buscar(personaId));
    }

    private Optional<OffsetDateTime> registrarFallo(Integer personaId, OffsetDateTime ahora) {
        AtomicReference<Optional<OffsetDateTime>> resultado = new AtomicReference<>();
        ejecutarEnTransaccion(() -> resultado.set(bloqueoLoginRepositorio.registrarFallo(personaId, ahora, MAX_INTENTOS,
                ahora.minusMinutes(BLOQUEO_MINUTOS), ahora.plusMinutes(BLOQUEO_MINUTOS))));
        return resultado.get();
    }

    private BloqueoLogin buscar(Integer personaId) {
        AtomicReference<BloqueoLogin> resultado = new AtomicReference<>();
        ejecutarEnTransaccion(() -> resultado.set(bloqueoLoginRepositorio.buscarPorPersona(personaId).orElse(null)));
        return resultado.get();
    }

    private Integer crearUsuario() {
        Persona persona = new Persona();
        persona.setCedulaRuc(cedulaAleatoria());
        persona.setApelli("Apellido de Prueba");
        persona.setNombre("Nombre de Prueba");
        persona.setEstado(Boolean.TRUE);

        PersUsua usuario = new PersUsua();
        usuario.setPersona(persona);
        usuario.setUsuari("usuario.test." + UUID.randomUUID().toString().substring(0, 8));
        usuario.setClave("hash-de-prueba");
        usuario.setCaducaClav(Boolean.FALSE);
        usuario.setEstado(Boolean.TRUE);

        ejecutarEnTransaccion(() -> {
            entityManager.persist(persona);
            entityManager.persist(usuario);
        });
        idsPersona.add(persona.getPersonaId());
        return persona.getPersonaId();
    }

    private String cedulaAleatoria() {
        long numero = Math.abs(UUID.randomUUID().getLeastSignificantBits()) % 10_000_000_000L;
        return String.format(Locale.ROOT, "%013d", numero);
    }

    private void ejecutarEnTransaccion(Runnable accion) {
        try {
            userTransaction.begin();
            accion.run();
            userTransaction.commit();
        } catch (Exception excepcion) {
            try {
                userTransaction.rollback();
            } catch (Exception excepcionRollback) {
                excepcion.addSuppressed(excepcionRollback);
            }
            throw new IllegalStateException("Error ejecutando operación transaccional en el test", excepcion);
        }
    }
}
