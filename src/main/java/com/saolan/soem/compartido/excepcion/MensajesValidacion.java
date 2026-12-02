package com.saolan.soem.compartido.excepcion;

/**
 * Mensajes de validacion compartidos por varios endpoints. Son constantes de
 * compilacion para poder usarlos en el atributo {@code message} de las
 * anotaciones de Bean Validation.
 */
public final class MensajesValidacion {

    /** Para el {@code @NotNull} del parametro de cuerpo: {@code @Valid} solo no rechaza un cuerpo vacio. */
    public static final String CUERPO_OBLIGATORIO = "El cuerpo de la solicitud es obligatorio";

    private MensajesValidacion() {
    }
}
