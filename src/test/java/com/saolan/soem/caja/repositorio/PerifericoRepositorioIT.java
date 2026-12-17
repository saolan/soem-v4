package com.saolan.soem.caja.repositorio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;

import org.jboss.arquillian.container.test.api.Deployment;
import org.jboss.arquillian.junit5.ArquillianExtension;
import org.jboss.shrinkwrap.api.Archive;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.importer.ZipImporter;
import org.jboss.shrinkwrap.api.spec.WebArchive;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.saolan.soem.caja.dto.PerifericoFiltroDTO;
import com.saolan.soem.caja.modelo.Periferico;
import com.saolan.soem.caja.modelo.TipoPeriferico;
import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;

import jakarta.annotation.Resource;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.UserTransaction;

/**
 * Test de integracion de {@link PerifericoRepositorio} y de las restricciones
 * de V19. Requiere la migracion V19 aplicada en la base.
 */
@ExtendWith(ArquillianExtension.class)
class PerifericoRepositorioIT {

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(PerifericoRepositorioIT.class.getPackage());
        return war;
    }

    @Inject
    private PerifericoRepositorio perifericoRepositorio;

    @PersistenceContext(unitName = "soemPU")
    private EntityManager entityManager;

    @Resource
    private UserTransaction userTransaction;

    private final List<Integer> idsCreados = new ArrayList<>();

    @AfterEach
    void limpiar() {
        ejecutarEnTransaccion(() -> {
            for (Integer id : idsCreados) {
                Periferico periferico = entityManager.find(Periferico.class, id);
                if (periferico != null) {
                    entityManager.remove(periferico);
                }
            }
        });
    }

    @Test
    void buscarCombo_deberiaIncluirSoloPerifericosActivos() {
        Periferico activo = crear(nuevoPeriferico(true));
        Periferico inactivo = crear(nuevoPeriferico(false));

        List<ComboDTO> combo = perifericoRepositorio.buscarCombo();

        assertTrue(combo.stream().anyMatch(c -> c.valor().equals(activo.getPerifericoId())));
        assertTrue(combo.stream().noneMatch(c -> c.valor().equals(inactivo.getPerifericoId())));
    }

    @Test
    void buscarPorDescri_deberiaIgnorarMayusculas_yRespetarExclusion() {
        Periferico periferico = crear(nuevoPeriferico(true));
        String descriEnMayusculas = periferico.getDescri().toUpperCase(Locale.ROOT);

        assertTrue(perifericoRepositorio.buscarPorDescri(descriEnMayusculas, null).isPresent());
        assertFalse(perifericoRepositorio.buscarPorDescri(descriEnMayusculas, periferico.getPerifericoId()).isPresent());
    }

    @Test
    void buscarPaginado_deberiaFiltrarPorDescriTipoYEstado_yContarCoherentemente() {
        Periferico periferico = crear(nuevoPeriferico(true));
        PerifericoFiltroDTO filtro = new PerifericoFiltroDTO(periferico.getDescri(), TipoPeriferico.IMPRESORA, true);
        PerifericoFiltroDTO otroTipo = new PerifericoFiltroDTO(periferico.getDescri(), TipoPeriferico.BALANZA, true);

        List<Periferico> resultado = perifericoRepositorio.buscarPaginado(filtro,
                new ParametrosBusqueda(1, 20, "tipo", "desc"));

        assertEquals(1, resultado.size());
        assertEquals(1L, perifericoRepositorio.contar(filtro));
        assertEquals(0L, perifericoRepositorio.contar(otroTipo));
    }

    /** V19 (uq_periferico_descri_sin_mayusculas): la base rechaza el duplicado aunque la aplicacion no lo valide. */
    @Test
    void persistir_deberiaFallar_cuandoDescriSeRepiteConOtrasMayusculas() {
        Periferico existente = crear(nuevoPeriferico(true));
        Periferico duplicado = nuevoPeriferico(true);
        duplicado.setDescri(existente.getDescri().toUpperCase(Locale.ROOT));

        assertThrows(IllegalStateException.class, () -> crear(duplicado));
    }

    /** V19 (chk_periferico_datos): la base rechaza valores fuera de rango aunque la aplicacion no los valide. */
    @Test
    void persistir_deberiaFallar_cuandoDatosEstaFueraDeRango() {
        Periferico invalido = nuevoPeriferico(true);
        invalido.setDatos((short) 9);

        assertThrows(IllegalStateException.class, () -> crear(invalido));
    }

    private Periferico crear(Periferico periferico) {
        ejecutarEnTransaccion(() -> entityManager.persist(periferico));
        idsCreados.add(periferico.getPerifericoId());
        return periferico;
    }

    private Periferico nuevoPeriferico(boolean estado) {
        Periferico periferico = new Periferico();
        periferico.setDescri("Periférico de prueba " + UUID.randomUUID().toString().substring(0, 8));
        periferico.setTipo(TipoPeriferico.IMPRESORA);
        periferico.setDestino("IMPRESORA-PRUEBA");
        periferico.setEstado(estado);
        return periferico;
    }

    private void ejecutarEnTransaccion(Runnable accion) {
        ejecutarEnTransaccion(() -> {
            accion.run();
            return null;
        });
    }

    private <T> T ejecutarEnTransaccion(Supplier<T> accion) {
        try {
            userTransaction.begin();
            T resultado = accion.get();
            userTransaction.commit();
            return resultado;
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
