package com.saolan.soem.configuracion.controlador;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.Paginacion;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.excepcion.MensajesValidacion;
import com.saolan.soem.compartido.seguridad.Accion;
import com.saolan.soem.compartido.seguridad.RequierePermiso;
import com.saolan.soem.configuracion.dto.CatalogosDocumentoDTO;
import com.saolan.soem.configuracion.dto.DocumentoDTO;
import com.saolan.soem.configuracion.dto.DocumentoFiltroDTO;
import com.saolan.soem.configuracion.servicio.DocumentoServicio;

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
 * Endpoints REST de los tipos de documento: una sola pantalla para el
 * documento y su especializacion (caja, egreso, ingreso, movimientos y
 * transaccion). El combo, filtrable por modulo, lo consumen cajas-documentos,
 * roles-documentos, los planes de cuentas por grupo y los modulos
 * transaccionales.
 */
@Path("/documentos")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class DocumentoControlador {

    // El permiso se controla a nivel de modulo (permisos 6000-6003).
    private static final String RECURSO = "configuracion-crud";

    @Inject
    private DocumentoServicio documentoServicio;

    @GET
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response buscar(
            @QueryParam("pagina") @DefaultValue("1") int pagina,
            @QueryParam("tamanio") @DefaultValue("20") int tamanio,
            @QueryParam("ordenarPor") @DefaultValue("descri") String ordenarPor,
            @QueryParam("direccion") @DefaultValue("asc") String direccion,
            @QueryParam("descri") String descri,
            @QueryParam("moduloId") Integer moduloId,
            @QueryParam("estado") Boolean estado) {

        ParametrosBusqueda parametrosBusqueda = new ParametrosBusqueda(pagina, tamanio, ordenarPor, direccion);
        DocumentoFiltroDTO filtro = new DocumentoFiltroDTO(descri, moduloId, estado);

        List<DocumentoDTO> resultado = documentoServicio.buscar(filtro, parametrosBusqueda);
        long totalRegistros = documentoServicio.contar(filtro);
        Paginacion paginacion = Paginacion.de(parametrosBusqueda.pagina(), parametrosBusqueda.tamanio(), totalRegistros);

        return Response.ok(RespuestaApi.exitoPaginado(resultado, paginacion)).build();
    }

    @GET
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response buscarPorId(@PathParam("id") Integer id) {
        return Response.ok(RespuestaApi.exito(documentoServicio.buscarPorId(id))).build();
    }

    /** Documentos activos; con {@code moduloId}, solo los de ese modulo. */
    @GET
    @Path("/combo")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response combo(@QueryParam("moduloId") Integer moduloId) {
        List<ComboDTO> resultado = documentoServicio.combo(moduloId);
        return Response.ok(RespuestaApi.exito(resultado)).build();
    }

    /**
     * Listas de seleccion del formulario y del filtro de modulo del listado:
     * modulos (parametros activos), tipos y codigos de comprobante del SRI, ambientes,
     * tipos de emision y las listas fijas. Una sola llamada en lugar de ocho
     * combos.
     */
    @GET
    @Path("/catalogos")
    @RequierePermiso(recurso = RECURSO, accion = Accion.BUSCAR)
    public Response catalogos() {
        CatalogosDocumentoDTO resultado = documentoServicio.catalogos();
        return Response.ok(RespuestaApi.exito(resultado)).build();
    }

    @POST
    @RequierePermiso(recurso = RECURSO, accion = Accion.CREAR)
    public Response crear(@NotNull(message = MensajesValidacion.CUERPO_OBLIGATORIO) @Valid DocumentoDTO documentoDTO) {
        DocumentoDTO creado = documentoServicio.crear(documentoDTO);
        return Response.status(Response.Status.CREATED)
                .entity(RespuestaApi.exito(creado, "Documento creado correctamente"))
                .build();
    }

    @PUT
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.MODIFICAR)
    public Response modificar(@PathParam("id") Integer id,
            @NotNull(message = MensajesValidacion.CUERPO_OBLIGATORIO) @Valid DocumentoDTO documentoDTO) {
        DocumentoDTO modificado = documentoServicio.modificar(id, documentoDTO);
        return Response.ok(RespuestaApi.exito(modificado, "Documento modificado correctamente")).build();
    }

    @DELETE
    @Path("/{id}")
    @RequierePermiso(recurso = RECURSO, accion = Accion.ELIMINAR)
    public Response eliminar(@PathParam("id") Integer id) {
        documentoServicio.eliminar(id);
        return Response.ok(RespuestaApi.<Void>exito(null, "Documento eliminado correctamente")).build();
    }

    /** Reactiva un documento eliminado: mismo permiso que el borrado logico (igual que DIMM). */
    @PUT
    @Path("/{id}/activar")
    @RequierePermiso(recurso = RECURSO, accion = Accion.ELIMINAR)
    public Response activar(@PathParam("id") Integer id) {
        DocumentoDTO activado = documentoServicio.activar(id);
        return Response.ok(RespuestaApi.exito(activado, "Documento activado correctamente")).build();
    }
}
