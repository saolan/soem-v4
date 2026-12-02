package com.saolan.soem.compartido.excepcion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.configuracion.dto.PrecioDTO;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbException;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.RollbackException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

/**
 * Tests unitarios de {@link ManejadorGlobalExcepciones}: se instancia
 * directo (no es un componente CDI con estado) y se invoca
 * {@link ManejadorGlobalExcepciones#toResponse(Throwable)} con cada tipo de
 * excepción soportado, verificando el código HTTP y que nunca se filtre un
 * mensaje técnico al cliente.
 */
class ManejadorGlobalExcepcionesTest {

    private static final String MENSAJE_ERROR_INTERNO = "Ocurrió un error interno. Contacte al administrador del sistema.";
    private static final String MENSAJE_DUPLICADO_EN_BASE =
            "Ya existe un registro con estos datos; actualice la información e intente nuevamente";

    private final ManejadorGlobalExcepciones manejador = new ManejadorGlobalExcepciones();

    @Test
    void toResponse_deberiaRetornar400_paraExcepcionValidacion() {
        ExcepcionValidacion excepcion = new ExcepcionValidacion("dato inválido",
                List.of(new ErrorCampo("campo", "detalle")));

        Response respuesta = manejador.toResponse(excepcion);

        assertEquals(400, respuesta.getStatus());
        assertCuerpo(respuesta, "dato inválido", 1);
    }

    @Test
    void toResponse_deberiaRetornar429_paraExcepcionDemasiadosIntentos() {
        Response respuesta = manejador.toResponse(new ExcepcionDemasiadosIntentos("cuenta bloqueada"));

        assertEquals(429, respuesta.getStatus());
        assertCuerpo(respuesta, "cuenta bloqueada", 0);
    }

    @Test
    void toResponse_deberiaRetornar404_paraExcepcionNoEncontrado() {
        Response respuesta = manejador.toResponse(new ExcepcionNoEncontrado("no existe"));

        assertEquals(404, respuesta.getStatus());
        assertCuerpo(respuesta, "no existe", 0);
    }

    @Test
    void toResponse_deberiaRetornar409_paraExcepcionConflicto() {
        Response respuesta = manejador.toResponse(new ExcepcionConflicto("ya existe"));

        assertEquals(409, respuesta.getStatus());
        assertCuerpo(respuesta, "ya existe", 0);
    }

    @Test
    void toResponse_deberiaRetornar401_paraExcepcionNoAutenticado() {
        Response respuesta = manejador.toResponse(new ExcepcionNoAutenticado("credenciales inválidas"));

        assertEquals(401, respuesta.getStatus());
        assertCuerpo(respuesta, "credenciales inválidas", 0);
    }

    @Test
    void toResponse_deberiaRetornar400_paraExcepcionNegocioGenerica() {
        Response respuesta = manejador.toResponse(new ExcepcionNegocio("regla de negocio violada"));

        assertEquals(400, respuesta.getStatus());
        assertCuerpo(respuesta, "regla de negocio violada", 0);
    }

    @Test
    void toResponse_deberiaExtraerNombreDeCampo_paraConstraintViolationException() {
        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> violacion = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn("crear.arg0.codigo");
        when(violacion.getPropertyPath()).thenReturn(path);
        when(violacion.getMessage()).thenReturn("El código es obligatorio");

        Response respuesta = manejador.toResponse(new ConstraintViolationException(Set.of(violacion)));

        assertEquals(400, respuesta.getStatus());
        RespuestaApi<?> cuerpo = (RespuestaApi<?>) respuesta.getEntity();
        assertEquals(1, cuerpo.errores().size());
        assertEquals("codigo", cuerpo.errores().get(0).campo());
        assertEquals("El código es obligatorio", cuerpo.errores().get(0).detalle());
    }

    @Test
    void toResponse_deberiaPropagarElStatus_paraWebApplicationException() {
        Response respuesta = manejador.toResponse(new WebApplicationException("no autorizado", Response.Status.FORBIDDEN));

        assertEquals(403, respuesta.getStatus());
    }

    @Test
    void toResponse_deberiaRetornar400ConElCampo_paraDecimalInvalidoEnElJson() throws Exception {
        JsonbException errorLectura;
        try (Jsonb jsonb = JsonbBuilder.create()) {
            errorLectura = assertThrows(JsonbException.class,
                    () -> jsonb.fromJson("{\"factor\":\"abc\"}", PrecioDTO.class));
        }
        // RESTEasy envuelve el error del lector del cuerpo; puede llegar como WebApplicationException.
        Response respuesta = manejador.toResponse(new BadRequestException("Unable to deserialize", errorLectura));

        assertEquals(400, respuesta.getStatus());
        RespuestaApi<?> cuerpo = (RespuestaApi<?>) respuesta.getEntity();
        assertEquals(1, cuerpo.errores().size());
        assertEquals("factor", cuerpo.errores().get(0).campo());
        assertEquals("El campo factor debe ser un número válido", cuerpo.errores().get(0).detalle());
    }

    @Test
    void toResponse_deberiaRetornar400SinCampo_siJsonbNoInformaLaPropiedad() {
        Response respuesta = manejador.toResponse(new RuntimeException(new ExcepcionDecimalInvalido()));

        assertEquals(400, respuesta.getStatus());
        ErrorCampo error = ((RespuestaApi<?>) respuesta.getEntity()).errores().get(0);
        assertEquals("", error.campo());
        assertEquals("El valor debe ser un número válido", error.detalle());
    }

    @Test
    void toResponse_deberiaRetornar500SinExponerElMensajeTecnico_paraExcepcionNoControlada() {
        Response respuesta = manejador.toResponse(new RuntimeException("NullPointerException en la línea 42, tabla sucursal, columna x"));

        assertEquals(500, respuesta.getStatus());
        RespuestaApi<?> cuerpo = (RespuestaApi<?>) respuesta.getEntity();
        assertEquals(MENSAJE_ERROR_INTERNO, cuerpo.mensaje());
        assertNotEquals("NullPointerException en la línea 42, tabla sucursal, columna x", cuerpo.mensaje());
        assertTrue(cuerpo.errores().isEmpty());
    }

    @Test
    void toResponse_deberiaRetornar409SinDetalleTecnico_cuandoLaBaseRechazaUnDuplicado() {
        SQLException unicidad = new SQLException("llave duplicada viola restricción de unicidad «uq_bodega_descri_sin_mayusculas»", "23505");

        Response respuesta = manejador.toResponse(new PersistenceException("could not execute statement", unicidad));

        assertEquals(409, respuesta.getStatus());
        RespuestaApi<?> cuerpo = (RespuestaApi<?>) respuesta.getEntity();
        assertEquals(MENSAJE_DUPLICADO_EN_BASE, cuerpo.mensaje());
        assertTrue(cuerpo.errores().isEmpty());
        assertFalse(cuerpo.toString().contains("uq_bodega"));
    }

    @Test
    void toResponse_deberiaRetornar409_cuandoElDuplicadoLlegaAlConfirmarLaTransaccion() throws Exception {
        // Dirty checking: el UPDATE se ejecuta al confirmar y JTA envuelve el error en RollbackException.
        RollbackException rollback = new RollbackException("ARJUNA016053");
        rollback.initCause(new PersistenceException(new SQLException("duplicado", "23505")));

        Response respuesta = manejador.toResponse(new RuntimeException(rollback));

        assertEquals(409, respuesta.getStatus());
    }

    @Test
    void toResponse_deberiaRetornar409_cuandoElDuplicadoVieneEnGetNextException() {
        SQLException lote = new SQLException("Batch entry 0 was aborted", "XX000");
        lote.setNextException(new SQLException("duplicado", "23505"));

        assertEquals(409, manejador.toResponse(new PersistenceException(lote)).getStatus());
    }

    @Test
    void toResponse_deberiaSeguirRetornando500_paraOtrosErroresDeBase() {
        SQLException claveForanea = new SQLException("viola la llave foránea", "23503");

        Response respuesta = manejador.toResponse(new PersistenceException(claveForanea));

        assertEquals(500, respuesta.getStatus());
        assertEquals(MENSAJE_ERROR_INTERNO, ((RespuestaApi<?>) respuesta.getEntity()).mensaje());
    }

    private void assertCuerpo(Response respuesta, String mensajeEsperado, int cantidadErrores) {
        RespuestaApi<?> cuerpo = (RespuestaApi<?>) respuesta.getEntity();
        assertEquals(mensajeEsperado, cuerpo.mensaje());
        assertEquals(cantidadErrores, cuerpo.errores().size());
        assertEquals(false, cuerpo.exito());
    }
}
