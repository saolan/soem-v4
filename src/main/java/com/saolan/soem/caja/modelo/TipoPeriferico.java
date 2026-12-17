package com.saolan.soem.caja.modelo;

/**
 * Tipo de dispositivo de un {@link Periferico}. Define que campos usa (ver
 * {@code PerifericoServicio}); los valores coinciden con
 * {@code chk_periferico_tipo} (V19).
 */
public enum TipoPeriferico {
    IMPRESORA,
    CAJA,
    DISPLAY_SERIE,
    DISPLAY_MONITOR,
    BALANZA
}
