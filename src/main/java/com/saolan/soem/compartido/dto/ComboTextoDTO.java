package com.saolan.soem.compartido.dto;

/**
 * Opcion de una lista de seleccion cuyo valor es un texto: dominios cerrados
 * (p. ej. nombres de un enum) y codigos que se guardan tal cual (p. ej. el
 * codigo de una tabla del SRI en DIMM). Para listas de registros, cuyo valor
 * es la clave primaria, usar {@link ComboDTO}.
 *
 * @param valor    texto que se envia en el campo del DTO
 * @param etiqueta texto a mostrar al usuario
 */
public record ComboTextoDTO(String valor, String etiqueta) {
}
