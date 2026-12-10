package com.saolan.soem.configuracion.controlador;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.Paginacion;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.excepcion.MensajesValidacion;
import com.saolan.soem.compartido.seguridad.Accion;
import com.saolan.soem.compartido.seguridad.RequierePermiso;
import com.saolan.soem.configuracion.dto.DimmDTO;
import com.saolan.soem.configuracion.dto.DimmFiltroDTO;
import com.saolan.soem.configuracion.dto.TablaDimmDTO;
import com.saolan.soem.configuracion.servicio.DimmServicio;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
 * Endpoints REST del catalogo DIMM (tablas de referencia del SRI). El combo se
 * filtra por tabla de referencia porque DIMM mezcla catalogos distintos
 * (retenciones, tipos de identificacion...). Para las formas de pago del SRI
 * usar {@code /formas-pago/combo-sri}, que fija {@code Tabla13} en el
 * servidor.
 */
@Path("/dimms")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class DimmControlador {

    // El permiso se controla a nivel de modulo (permisos 6000-6003).
    private static final String RECURSO = "configuracion-crud";

    @Inject
    private DimmServicio dimmServicio;

    @GET
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response buscar(
            @QueryParam("pagina") @DefaultValue("1") int pagina,
            @QueryParam("tamanio") @DefaultValue("20") int tamanio,
            @QueryParam("ordenarPor") @DefaultValue("tablaRefe") String ordenarPor,
            @QueryParam("direccion") @DefaultValue("asc") String direccion,
            @QueryParam("tablaRefe") String tablaRefe,
            @QueryParam("codigo") String codigo,
            @QueryParam("descri") String descri,
            @QueryParam("estado") Boolean estado) {

        ParametrosBusqueda parametrosBusqueda = new ParametrosBusqueda(pagina, tamanio, ordenarPor, direccion);
        DimmFiltroDTO filtro = new DimmFiltroDTO(tablaRefe, codigo, descri, estado);

        List<DimmDTO> resultado = dimmServicio.buscar(filtro, parametrosBusqueda);
        long totalRegistros = dimmServicio.contar(filtro);
        Paginacion paginacion = Paginacion.de(parametrosBusqueda.pagina(), parametrosBusqueda.tamanio(), totalRegistros);

        return Response.ok(RespuestaApi.exitoPaginado(resultado, paginacion)).build();
    }

    @GET
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response buscarPorId(@PathParam("id") Integer id) {
        return Response.ok(RespuestaApi.exito(dimmServicio.buscarPorId(id))).build();
    }

    @GET
    @Path("/combo")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response combo(
            @QueryParam("tablaRefe")
            @NotBlank(message = "La tabla de referencia es obligatoria")
            @Size(max = 32, message = "La tabla de referencia no puede superar los 32 caracteres")
            String tablaRefe) {
        List<ComboDTO> resultado = dimmServicio.combo(tablaRefe);
        return Response.ok(RespuestaApi.exito(resultado)).build();
    }

    /** Tablas de referencia distintas, para el filtro {@code tablaRefe} del listado. */
    @GET
    @Path("/tablas")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response tablas() {
        List<TablaDimmDTO> resultado = dimmServicio.tablas();
        return Response.ok(RespuestaApi.exito(resultado)).build();
    }

    @POST
    @RequierePermiso(recurso = RECURSO, accion = Accion.CREAR)
    public Response crear(@NotNull(message = MensajesValidacion.CUERPO_OBLIGATORIO) @Valid DimmDTO dimmDTO) {
        DimmDTO creado = dimmServicio.crear(dimmDTO);
        return Response.status(Response.Status.CREATED)
                .entity(RespuestaApi.exito(creado, "Registro DIMM creado correctamente"))
                .build();
    }

    @PUT
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.MODIFICAR)
    public Response modificar(@PathParam("id") Integer id, @NotNull(message = MensajesValidacion.CUERPO_OBLIGATORIO) @Valid DimmDTO dimmDTO) {
        DimmDTO modificado = dimmServicio.modificar(id, dimmDTO);
        return Response.ok(RespuestaApi.exito(modificado, "Registro DIMM modificado correctamente")).build();
    }

    @DELETE
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.ELIMINAR)
    public Response eliminar(@PathParam("id") Integer id) {
        dimmServicio.eliminar(id);
        return Response.ok(RespuestaApi.<Void>exito(null, "Registro DIMM eliminado correctamente")).build();
    }

    /** Reactiva un registro eliminado: mismo permiso que el borrado logico (igual que precios). */
    @PUT
    @Path("/{id}/activar")
    @RequierePermiso(recurso = RECURSO, accion = Accion.ELIMINAR)
    public Response activar(@PathParam("id") Integer id) {
        DimmDTO activado = dimmServicio.activar(id);
        return Response.ok(RespuestaApi.exito(activado, "Registro DIMM activado correctamente")).build();
    }
}
