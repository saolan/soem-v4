package com.saolan.soem.configuracion.controlador;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.Paginacion;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.excepcion.MensajesValidacion;
import com.saolan.soem.compartido.seguridad.Accion;
import com.saolan.soem.compartido.seguridad.RequierePermiso;
import com.saolan.soem.configuracion.dto.FormPagoDTO;
import com.saolan.soem.configuracion.dto.FormPagoFiltroDTO;
import com.saolan.soem.configuracion.servicio.FormPagoServicio;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Endpoints REST del catalogo FORM_PAGO (formas de pago/cobro). El combo lo
 * consumen roles-formas-pago, cajas-formas-pago, el plan de cuentas por
 * forma de pago y los movimientos de ingreso/egreso.
 */
@Path("/formas-pago")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class FormPagoControlador {

    // El permiso se controla a nivel de modulo (permisos 6000-6003).
    private static final String RECURSO = "configuracion-crud";

    @Inject
    private FormPagoServicio formPagoServicio;

    @GET
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response buscar(
            @QueryParam("pagina") @DefaultValue("1") int pagina,
            @QueryParam("tamanio") @DefaultValue("20") int tamanio,
            @QueryParam("ordenarPor") @DefaultValue("descri") String ordenarPor,
            @QueryParam("direccion") @DefaultValue("asc") String direccion,
            @QueryParam("descri") String descri,
            @QueryParam("modulo") String modulo,
            @QueryParam("tipo") String tipo,
            @QueryParam("estado") Boolean estado) {

        ParametrosBusqueda parametrosBusqueda = new ParametrosBusqueda(pagina, tamanio, ordenarPor, direccion);
        FormPagoFiltroDTO filtro = new FormPagoFiltroDTO(descri, modulo, tipo, estado);

        List<FormPagoDTO> resultado = formPagoServicio.buscar(filtro, parametrosBusqueda);
        long totalRegistros = formPagoServicio.contar(filtro);
        Paginacion paginacion = Paginacion.de(parametrosBusqueda.pagina(), parametrosBusqueda.tamanio(), totalRegistros);

        return Response.ok(RespuestaApi.exitoPaginado(resultado, paginacion)).build();
    }

    @GET
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response buscarPorId(@PathParam("id") Integer id) {
        return Response.ok(RespuestaApi.exito(formPagoServicio.buscarPorId(id))).build();
    }

    @GET
    @Path("/combo")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response combo() {
        List<ComboDTO> resultado = formPagoServicio.combo();
        return Response.ok(RespuestaApi.exito(resultado)).build();
    }

    /** Formas de pago del SRI (DIMM de Tabla13) para el campo {@code dimmId} del formulario. */
    @GET
    @Path("/combo-sri")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response comboSri() {
        List<ComboDTO> resultado = formPagoServicio.comboSri();
        return Response.ok(RespuestaApi.exito(resultado)).build();
    }

    @POST
    @RequierePermiso(recurso = RECURSO, accion = Accion.CREAR)
    public Response crear(@NotNull(message = MensajesValidacion.CUERPO_OBLIGATORIO) @Valid FormPagoDTO formPagoDTO) {
        FormPagoDTO creada = formPagoServicio.crear(formPagoDTO);
        return Response.status(Response.Status.CREATED)
                .entity(RespuestaApi.exito(creada, "Forma de pago creada correctamente"))
                .build();
    }

    @PUT
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.MODIFICAR)
    public Response modificar(@PathParam("id") Integer id, @NotNull(message = MensajesValidacion.CUERPO_OBLIGATORIO) @Valid FormPagoDTO formPagoDTO) {
        FormPagoDTO modificada = formPagoServicio.modificar(id, formPagoDTO);
        return Response.ok(RespuestaApi.exito(modificada, "Forma de pago modificada correctamente")).build();
    }

    @DELETE
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.ELIMINAR)
    public Response eliminar(@PathParam("id") Integer id) {
        formPagoServicio.eliminar(id);
        return Response.ok(RespuestaApi.<Void>exito(null, "Forma de pago eliminada correctamente")).build();
    }

    /** Reactiva una forma de pago eliminada: mismo permiso que el borrado logico (igual que precios). */
    @PUT
    @Path("/{id}/activar")
    @RequierePermiso(recurso = RECURSO, accion = Accion.ELIMINAR)
    public Response activar(@PathParam("id") Integer id) {
        FormPagoDTO activada = formPagoServicio.activar(id);
        return Response.ok(RespuestaApi.exito(activada, "Forma de pago activada correctamente")).build();
    }
}
