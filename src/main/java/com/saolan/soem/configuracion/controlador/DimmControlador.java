package com.saolan.soem.configuracion.controlador;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.seguridad.Accion;
import com.saolan.soem.compartido.seguridad.RequierePermiso;
import com.saolan.soem.configuracion.servicio.DimmServicio;

import jakarta.inject.Inject;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Endpoints REST de DIMM (tablas de referencia del SRI). Por ahora solo el
 * combo, filtrado por tabla de referencia porque DIMM mezcla catalogos
 * distintos (retenciones, tipos de identificacion...). Para las formas de
 * pago del SRI usar {@code /formas-pago/combo-sri}, que fija {@code Tabla13}
 * en el servidor. El CRUD de DIMM queda pendiente.
 */
@Path("/dimms")
@Produces(MediaType.APPLICATION_JSON)
public class DimmControlador {

    // El permiso se controla a nivel de modulo (permisos 6000-6003).
    private static final String RECURSO = "configuracion-crud";

    @Inject
    private DimmServicio dimmServicio;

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
}
