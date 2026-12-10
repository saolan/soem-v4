package com.saolan.soem.configuracion.dto;

/**
 * Tabla de referencia de DIMM, para el filtro del listado
 * ({@code GET /dimms/tablas}).
 *
 * @param tablaRefe identificador de la tabla (p. ej. {@code Tabla13})
 * @param tablaDesc descripcion de la tabla (p. ej. "Formas de pago / cobro")
 */
public record TablaDimmDTO(String tablaRefe, String tablaDesc) {
}
