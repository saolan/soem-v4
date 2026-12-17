package com.saolan.soem.caja.controlador;

import java.util.List;

import com.saolan.soem.caja.dto.PerifericoDTO;
import com.saolan.soem.caja.dto.PerifericoFiltroDTO;
import com.saolan.soem.caja.modelo.TipoPeriferico;
import com.saolan.soem.caja.servicio.PerifericoServicio;
import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.Paginacion;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.excepcion.MensajesValidacion;
import com.saolan.soem.compartido.seguridad.Accion;
import com.saolan.soem.compartido.seguridad.RequierePermiso;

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
 * Endpoints REST del catalogo PERIFERICO. El combo lo consume la asignacion
 * de perifericos a cajas ({@code CAJA_PERI}).
 */
@Path("/perifericos")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class PerifericoControlador {

    // El permiso se controla a nivel de modulo (permisos 1000-1003).
    private static final String RECURSO = "caja-crud";

    @Inject
    private PerifericoServicio perifericoServicio;

    @GET
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response buscar(
            @QueryParam("pagina") @DefaultValue("1") int pagina,
            @QueryParam("tamanio") @DefaultValue("20") int tamanio,
            @QueryParam("ordenarPor") @DefaultValue("descri") String ordenarPor,
            @QueryParam("direccion") @DefaultValue("asc") String direccion,
            @QueryParam("descri") String descri,
            @QueryParam("tipo") TipoPeriferico tipo,
            @QueryParam("estado") Boolean estado) {

        ParametrosBusqueda parametrosBusqueda = new ParametrosBusqueda(pagina, tamanio, ordenarPor, direccion);
        PerifericoFiltroDTO filtro = new PerifericoFiltroDTO(descri, tipo, estado);

        List<PerifericoDTO> resultado = perifericoServicio.buscar(filtro, parametrosBusqueda);
        long totalRegistros = perifericoServicio.contar(filtro);
        Paginacion paginacion = Paginacion.de(parametrosBusqueda.pagina(), parametrosBusqueda.tamanio(), totalRegistros);

        return Response.ok(RespuestaApi.exitoPaginado(resultado, paginacion)).build();
    }

    @GET
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response buscarPorId(@PathParam("id") Integer id) {
        return Response.ok(RespuestaApi.exito(perifericoServicio.buscarPorId(id))).build();
    }

    @GET
    @Path("/combo")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response combo() {
        List<ComboDTO> resultado = perifericoServicio.combo();
        return Response.ok(RespuestaApi.exito(resultado)).build();
    }

    @POST
    @RequierePermiso(recurso = RECURSO, accion = Accion.CREAR)
    public Response crear(@NotNull(message = MensajesValidacion.CUERPO_OBLIGATORIO) @Valid PerifericoDTO perifericoDTO) {
        PerifericoDTO creado = perifericoServicio.crear(perifericoDTO);
        return Response.status(Response.Status.CREATED)
                .entity(RespuestaApi.exito(creado, "Periférico creado correctamente"))
                .build();
    }

    @PUT
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.MODIFICAR)
    public Response modificar(@PathParam("id") Integer id,
            @NotNull(message = MensajesValidacion.CUERPO_OBLIGATORIO) @Valid PerifericoDTO perifericoDTO) {
        PerifericoDTO modificado = perifericoServicio.modificar(id, perifericoDTO);
        return Response.ok(RespuestaApi.exito(modificado, "Periférico modificado correctamente")).build();
    }

    @DELETE
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.ELIMINAR)
    public Response eliminar(@PathParam("id") Integer id) {
        perifericoServicio.eliminar(id);
        return Response.ok(RespuestaApi.<Void>exito(null, "Periférico eliminado correctamente")).build();
    }

    /** Reactiva un periferico eliminado: mismo permiso que el borrado logico (igual que bodegas). */
    @PUT
    @Path("/{id}/activar")
    @RequierePermiso(recurso = RECURSO, accion = Accion.ELIMINAR)
    public Response activar(@PathParam("id") Integer id) {
        PerifericoDTO activado = perifericoServicio.activar(id);
        return Response.ok(RespuestaApi.exito(activado, "Periférico activado correctamente")).build();
    }
}
