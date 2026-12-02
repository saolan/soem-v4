package com.saolan.soem.compartido.excepcion;

/**
 * Cuenta bloqueada temporalmente por exceso de intentos fallidos de inicio
 * de sesion. Se traduce a HTTP 429 (Too Many Requests), para que el frontend
 * la distinga de unas credenciales invalidas (401).
 */
public class ExcepcionDemasiadosIntentos extends ExcepcionNegocio {

    private static final long serialVersionUID = 1L;

    public ExcepcionDemasiadosIntentos(String mensaje) {
        super(mensaje);
    }
}
